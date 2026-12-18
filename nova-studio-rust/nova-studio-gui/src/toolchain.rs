//! Native Studio uses the same classpath and dispatcher as bin/nova.
use anyhow::{bail, ensure, Context, Result};
use serde_json::{json, Value};
use std::{fs, io::Write, path::Path, process::Stdio};

pub use nova_studio_core::installation::{home, java};

pub fn cli(root: &Path, cwd: &Path, args: &[String]) -> Result<String> {
    let output = java(root, cwd, "dev.nova.devtools.NovaCli")?
        .args(args)
        .output()
        .context("Start JDK 17")?;
    let log = format!(
        "{}{}",
        String::from_utf8_lossy(&output.stdout),
        String::from_utf8_lossy(&output.stderr)
    );
    ensure!(
        output.status.success(),
        "nova {} ({})\n{}",
        args.join(" "),
        output.status,
        log
    );
    Ok(log)
}

fn exchange(root: &Path, cwd: &Path, class: &str, requests: Vec<Value>) -> Result<Vec<Value>> {
    let mut proc = java(root, cwd, class)?
        .stdin(Stdio::piped())
        .stdout(Stdio::piped())
        .stderr(Stdio::piped())
        .spawn()?;
    {
        let mut pipe = proc.stdin.take().context("Missing adapter input")?;
        for request in requests {
            let data = serde_json::to_vec(&request)?;
            write!(pipe, "Content-Length: {}\r\n\r\n", data.len())?;
            pipe.write_all(&data)?;
        }
    }
    let output = proc.wait_with_output()?;
    let errors = String::from_utf8_lossy(&output.stderr);
    ensure!(output.status.success(), "Adapter failed: {}", errors);
    let mut bytes = output.stdout.as_slice();
    let mut replies = Vec::new();
    while !bytes.is_empty() {
        let end = bytes
            .windows(4)
            .position(|w| w == b"\r\n\r\n")
            .context("Missing protocol header")?;
        let n = std::str::from_utf8(&bytes[..end])?
            .strip_prefix("Content-Length: ")
            .context("Bad protocol header")?
            .parse::<usize>()?;
        bytes = &bytes[end + 4..];
        let value: Value = serde_json::from_slice(bytes.get(..n).context("Short reply")?)?;
        if value.get("error").is_some() || value["success"] == false {
            bail!("{}\n{}", value, errors);
        }
        replies.push(value);
        bytes = &bytes[n..];
    }
    Ok(replies)
}

pub fn diagnostics(root: &Path, cwd: &Path, file: &Path, text: &str) -> Result<String> {
    let uri = lsp_types::Url::from_file_path(file)
        .map_err(|_| anyhow::anyhow!("Invalid document path"))?;
    let frames = exchange(
        root,
        cwd,
        "dev.nova.devtools.lsp.NovaLanguageServer",
        vec![
            json!({"jsonrpc":"2.0","id":1,"method":"initialize","params":{"capabilities":{}}}),
            json!({"jsonrpc":"2.0","method":"initialized","params":{}}),
            json!({"jsonrpc":"2.0","method":"textDocument/didOpen","params":{"textDocument":{"uri":uri,"languageId":"nova","version":1,"text":text}}}),
            json!({"jsonrpc":"2.0","id":2,"method":"textDocument/diagnostic","params":{"textDocument":{"uri":uri}}}),
            json!({"jsonrpc":"2.0","id":3,"method":"shutdown"}),
            json!({"jsonrpc":"2.0","method":"exit"}),
        ],
    )?;
    let items = frames
        .iter()
        .find(|f| f["id"] == 2)
        .and_then(|f| f["result"]["items"].as_array())
        .context("No LSP diagnostics response")?;
    let mut log = format!("{} diagnostics\n", items.len());
    for d in items {
        let p = &d["range"]["start"];
        log += &format!(
            "{}:{} {} {}\n",
            p["line"].as_u64().unwrap_or(0) + 1,
            p["character"].as_u64().unwrap_or(0) + 1,
            d["code"],
            d["message"]
        );
    }
    Ok(log)
}

pub fn trace(root: &Path, cwd: &Path) -> Result<String> {
    let requests = [
        "initialize",
        "launch",
        "threads",
        "stackTrace",
        "continue",
        "disconnect",
    ]
    .iter()
    .enumerate()
    .map(|(i, c)| json!({"seq":i+1,"type":"request","command":c,"arguments":{"threadId":1}}))
    .collect();
    let frames = exchange(
        root,
        cwd,
        "dev.nova.devtools.debugger.HostDebugAdapter",
        requests,
    )?;
    ensure!(
        frames.iter().any(|f| f["event"] == "terminated"),
        "Host did not finish"
    );
    let stack = frames
        .iter()
        .find(|f| f["command"] == "stackTrace")
        .and_then(|f| f["body"]["stackFrames"].as_array())
        .context("Missing DAP stack")?;
    Ok(stack
        .iter()
        .map(|f| format!("{}  JVM line {}\n", f["name"], f["line"]))
        .collect())
}

pub fn save(path: &Path, previous: &str, text: &str) -> Result<()> {
    ensure!(
        !path.is_symlink() && fs::read_to_string(path)? == previous,
        "File changed externally. Reopen before saving."
    );
    let temp = path.with_extension(format!("nova-save-{}", std::process::id()));
    let mut file = fs::OpenOptions::new()
        .create_new(true)
        .write(true)
        .open(&temp)?;
    let result = (|| -> Result<()> {
        file.set_permissions(fs::metadata(path)?.permissions())?;
        file.write_all(text.as_bytes())?;
        file.sync_all()?;
        drop(file);
        fs::rename(&temp, path)?;
        Ok(())
    })();
    if result.is_err() {
        let _ = fs::remove_file(temp);
    }
    result
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn prevent_stale_save() -> Result<()> {
        let dir = std::env::temp_dir().join(format!("studio-save-{}", std::process::id()));
        fs::create_dir(&dir)?;
        let p = dir.join("main.nova");
        fs::write(&p, "first")?;
        save(&p, "first", "second")?;
        assert!(save(&p, "first", "third").is_err());
        assert_eq!(fs::read_to_string(&p)?, "second");
        fs::remove_file(p)?;
        fs::remove_dir(dir)?;
        Ok(())
    }
}
