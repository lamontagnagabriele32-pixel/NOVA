//! Project workspace. All CLI operations run on a worker; no command string is evaluated by a shell.
use crate::toolchain as tools;
use anyhow::{ensure, Context, Result};
use eframe::egui::{self, RichText};
use std::{
    fs,
    path::{Path, PathBuf},
    sync::mpsc::{channel, Receiver},
    time::Duration,
};

struct Document {
    path: PathBuf,
    saved: String,
    text: String,
}
impl Document {
    fn open(root: &Path, path: &Path) -> Result<Self> {
        let path = path.canonicalize()?;
        ensure!(
            path.starts_with(root.canonicalize()?) && path.is_file(),
            "File outside project"
        );
        ensure!(
            path.metadata()?.len() <= 4_000_000,
            "File too large for editor"
        );
        let text = fs::read_to_string(&path)?;
        Ok(Self {
            path,
            saved: text.clone(),
            text,
        })
    }
    fn save(&mut self) -> Result<()> {
        if self.saved != self.text {
            tools::save(&self.path, &self.saved, &self.text)?;
            self.saved.clone_from(&self.text);
        }
        Ok(())
    }
}

// Read-only operations such as opening documentation must never save an editor buffer.
fn saves_document(action: &str, args: &[String]) -> bool {
    let command = if action == "Terminal" {
        args.first().map(String::as_str).unwrap_or_default()
    } else {
        action
    };
    matches!(
        command.to_ascii_lowercase().as_str(),
        "validate" | "build" | "test" | "runclient" | "debug" | "reload" | "check"
    )
}

pub struct Workspace {
    home: String,
    location: String,
    name: String,
    template: String,
    project: Option<PathBuf>,
    files: Vec<PathBuf>,
    doc: Option<Document>,
    task: Option<Receiver<Result<String>>>,
    action: String,
    output: String,
    history: String,
    terminal: String,
    dark: bool,
    offline: bool,
    dependencies: String,
    scenario: Option<usize>,
    failure: bool,
}

impl Workspace {
    pub fn new(cc: &eframe::CreationContext<'_>) -> Self {
        let verify = std::env::args().any(|a| a == "--verify-workspace");
        let mut app = Self {
            home: tools::home().display().to_string(),
            location: std::env::current_dir()
                .unwrap_or_default()
                .display()
                .to_string(),
            name: "StudioMod".into(),
            template: "hello-world".into(),
            project: None,
            files: vec![],
            doc: None,
            task: None,
            action: String::new(),
            output: String::new(),
            history: String::new(),
            terminal: "help".into(),
            dark: true,
            offline: true,
            dependencies: String::new(),
            scenario: verify.then_some(0),
            failure: false,
        };
        if !verify {
            if let Some(storage) = cc.storage {
                app.dark = storage.get_string("theme").as_deref() != Some("light");
                if app.home.is_empty() {
                    app.home = storage.get_string("mdk").unwrap_or_default();
                }
            }
            if Path::new(&app.location).join("nova.mod.json").is_file() {
                let result = app.open();
                app.report(result);
            }
        }
        app
    }
    fn dirty(&self) -> bool {
        self.doc.as_ref().is_some_and(|d| d.text != d.saved)
    }
    fn report(&mut self, result: Result<()>) {
        if let Err(e) = result {
            self.failure = true;
            self.output = format!("{e:#}");
            eprintln!("{}", self.output);
        }
    }
    fn open(&mut self) -> Result<()> {
        ensure!(!self.dirty(), "Save the current file first");
        let dir = PathBuf::from(&self.location);
        ensure!(dir.is_absolute(), "Enter an absolute project directory");
        let dir = dir.canonicalize()?;
        let manifest = Document::open(&dir, &dir.join("nova.mod.json"))?;
        let meta: serde_json::Value = serde_json::from_str(&manifest.text)?;
        let main = meta["main"]
            .as_str()
            .context("Missing main in nova.mod.json")?;
        let doc = Document::open(&dir, &dir.join(main))?;
        let mut files = vec![];
        for entry in walkdir::WalkDir::new(&dir)
            .max_depth(16)
            .into_iter()
            .filter_entry(|e| {
                !matches!(
                    e.file_name().to_str(),
                    Some(".git" | ".nova" | "build" | "target" | "node_modules")
                )
            })
        {
            let item = entry?;
            if item.file_type().is_file()
                && matches!(
                    item.path().extension().and_then(|s| s.to_str()),
                    Some("nova" | "json" | "md" | "txt" | "mcmeta")
                )
            {
                files.push(item.into_path());
            }
        }
        files.sort();
        self.dependencies = if dir.join("deps/core/nova.mod.json").is_file() {
            "deps/core".into()
        } else {
            String::new()
        };
        self.files = files;
        self.doc = Some(doc);
        self.project = Some(dir);
        self.failure = false;
        self.output = "Opened project. Run Validate to check the dependency graph.".into();
        Ok(())
    }
    fn start(&mut self, action: &str, mut args: Vec<String>) -> Result<()> {
        ensure!(self.task.is_none(), "A process is already running");
        let home = PathBuf::from(&self.home);
        let mut cwd = self
            .project
            .clone()
            .unwrap_or_else(|| PathBuf::from(&self.location));
        if action == "create" {
            ensure!(!self.dirty(), "Save your changes first");
            cwd = PathBuf::from(&self.location);
            args = vec![
                "create".into(),
                self.name.clone(),
                "--template".into(),
                self.template.clone(),
            ];
        } else if saves_document(action, &args) {
            if let Some(doc) = &mut self.doc {
                doc.save()?;
            }
        }
        if matches!(action, "validate" | "build" | "test" | "runClient") {
            for dep in self
                .dependencies
                .lines()
                .map(str::trim)
                .filter(|s| !s.is_empty())
            {
                args.extend(["--mod".into(), dep.into()]);
            }
        }
        ensure!(
            cwd.is_absolute() && cwd.is_dir(),
            "Select an existing absolute directory"
        );
        let source = self.doc.as_ref().map(|d| (d.path.clone(), d.text.clone()));
        let (sender, receiver) = channel();
        self.action = action.into();
        self.output = format!("Running {action} …");
        self.task = Some(receiver);
        self.failure = false;
        let action = action.to_owned();
        std::thread::spawn(move || {
            let result = (|| -> Result<String> {
                match action.as_str() {
                    "Diagnostics" => {
                        let (file, text) = source.context("Open a Nova source file")?;
                        ensure!(
                            file.extension().is_some_and(|v| v == "nova"),
                            "Select a .nova source file"
                        );
                        tools::diagnostics(&home, &cwd, &file, &text)
                    }
                    "Debug" => tools::trace(&home, &cwd),
                    "Docs" => fs::read_to_string(if home.join("mdk.json").exists() {
                        home.join("docs/CLI.md")
                    } else {
                        home.join("NOVA_CLI_REFERENCE.md")
                    })
                    .map_err(Into::into),
                    _ => tools::cli(&home, &cwd, &args),
                }
            })();
            let _ = sender.send(result);
        });
        Ok(())
    }
    fn poll(&mut self) -> Result<()> {
        let Some(rx) = &self.task else { return Ok(()) };
        let result = rx.try_recv();
        if matches!(result, Err(std::sync::mpsc::TryRecvError::Empty)) {
            return Ok(());
        }
        self.task = None;
        let log = match result? {
            Ok(log) => log,
            Err(error) => {
                self.history += &format!("\n> {} failed\n{error:#}", self.action);
                return Err(error);
            }
        };
        if self.scenario.is_some() {
            let expected: &[&str] = match self.action.as_str() {
                "Diagnostics" => &["0 diagnostics"],
                "Debug" => &["nova_gen.", ".dispatch"],
                "runClient" => &[
                    "mod studiomod: LOADED",
                    "Studio saved this edit!",
                    "Backend library",
                    "stopped by --stop-on",
                ],
                "build" => &["-source.zip"],
                "test" => &["Loader initialization and teardown"],
                _ => &[],
            };
            for marker in expected {
                ensure!(log.contains(marker), "Missing {marker}\n{log}");
            }
            println!("{}: {}", self.action, log);
        }
        self.history += &format!("\n> {}\n{}", self.action, log);
        if self.history.len() > 1_000_000 {
            self.history = log.clone();
        }
        if self.action == "create" {
            self.location = PathBuf::from(&self.location)
                .join(&self.name)
                .display()
                .to_string();
            self.open()?;
        }
        self.output = log;
        Ok(())
    }
    fn scenario_step(&mut self, ctx: &egui::Context) -> Result<()> {
        let Some(i) = self.scenario else {
            return Ok(());
        };
        if self.task.is_some() {
            return Ok(());
        }
        if self.failure {
            ctx.send_viewport_cmd(egui::ViewportCommand::Close);
            return Ok(());
        }
        self.scenario = Some(i + 1);
        match i {
            0 => self.start("create", vec![])?,
            1 => {
                let doc = self.doc.as_mut().context("No document")?;
                ensure!(
                    doc.text.contains("Hello from StudioMod!"),
                    "Unexpected template"
                );
                doc.text = doc
                    .text
                    .replace("Hello from StudioMod!", "Studio saved this edit!");
                doc.save()?;
                self.start("Diagnostics", vec![])?;
            }
            2..=4 => {
                let cmd = ["validate", "build", "test"][i - 2];
                self.start(cmd, vec![cmd.into()])?;
            }
            5 => self.start("Debug", vec![])?,
            6 => self.start(
                "runClient",
                [
                    "runClient",
                    "--offline",
                    "--game-dir",
                    "game",
                    "--stop-on",
                    "Backend library",
                    "--max-seconds",
                    "90",
                ]
                .into_iter()
                .map(String::from)
                .collect(),
            )?,
            _ => {
                self.scenario = None;
                println!("STUDIO WORKSPACE VERIFIED");
                ctx.send_viewport_cmd(egui::ViewportCommand::Close);
            }
        }
        Ok(())
    }
    fn controls(&mut self, ui: &mut egui::Ui) -> Result<()> {
        ui.horizontal_wrapped(|ui| {
            ui.heading(
                RichText::new("NOVA  /  Studio").color(egui::Color32::from_rgb(157, 134, 255)),
            );
            ui.label("Minecraft 1.20.1   ·   JDK 17");
            ui.checkbox(&mut self.dark, "Dark theme");
            ui.checkbox(&mut self.offline, "Offline client");
        });
        let mut result = Ok(());
        ui.add_enabled_ui(self.task.is_none(), |ui| {
            ui.horizontal(|ui| {
                ui.label("MDK");
                ui.add(egui::TextEdit::singleline(&mut self.home).desired_width(420.));
                if ui.button("Docs").clicked() {
                    result = self.start("Docs", vec![]);
                }
                if ui.button("Doctor").clicked() {
                    result = self.start("doctor", vec!["doctor".into()]);
                }
            });
            ui.horizontal_wrapped(|ui| {
                ui.label("Project or parent");
                ui.add(egui::TextEdit::singleline(&mut self.location).desired_width(350.));
                if ui.button("Open / Refresh").clicked() {
                    result = self.open();
                }
                ui.add(egui::TextEdit::singleline(&mut self.name).desired_width(110.));
                egui::ComboBox::from_id_salt("template")
                    .selected_text(&self.template)
                    .show_ui(ui, |ui| {
                        for key in ["hello-world", "content", "resources", "dependency"] {
                            ui.selectable_value(&mut self.template, key.to_string(), key);
                        }
                    });
                if ui.button("Create").clicked() {
                    result = self.start("create", vec![]);
                }
            });
            ui.add_enabled_ui(self.project.is_some(), |ui| {
                ui.horizontal_wrapped(|ui| {
                    if ui.button("Save").clicked()
                        || ui.input_mut(|i| i.consume_key(egui::Modifiers::COMMAND, egui::Key::S))
                    {
                        if let Some(doc) = &mut self.doc {
                            result = doc.save();
                        }
                    }
                    for cmd in [
                        "Diagnostics",
                        "validate",
                        "build",
                        "test",
                        "Debug",
                        "runClient",
                    ] {
                        if ui.button(cmd).clicked() {
                            let mut args = vec![cmd.into()];
                            if cmd == "runClient" && self.offline {
                                args.push("--offline".into());
                            }
                            result = self.start(cmd, args);
                        }
                    }
                    ui.weak("Debug captures the DevHost entry stack. Source stepping unavailable.");
                })
            });
        });
        result
    }
}

impl eframe::App for Workspace {
    fn save(&mut self, storage: &mut dyn eframe::Storage) {
        storage.set_string("theme", if self.dark { "dark" } else { "light" }.into());
        storage.set_string("mdk", self.home.clone());
    }
    fn update(&mut self, ctx: &egui::Context, _frame: &mut eframe::Frame) {
        let result = self.poll();
        self.report(result);
        let result = self.scenario_step(ctx);
        self.report(result);
        if self.task.is_some() || self.scenario.is_some() {
            ctx.request_repaint_after(Duration::from_millis(100));
        }
        if ctx.input(|i| i.viewport().close_requested())
            && (self.task.is_some() || self.dirty())
            && self.scenario.is_none()
        {
            ctx.send_viewport_cmd(egui::ViewportCommand::CancelClose);
            self.output =
                "Wait for active processes. Save or discard unsaved changes before closing.".into();
        }
        ctx.set_visuals(if self.dark {
            egui::Visuals::dark()
        } else {
            egui::Visuals::light()
        });
        egui::TopBottomPanel::top("actions").show(ctx, |ui| {
            let r = self.controls(ui);
            self.report(r);
        });
        egui::SidePanel::left("explorer")
            .default_width(235.)
            .show(ctx, |ui| {
                ui.heading("Explorer");
                if let Some(dir) = self.project.clone() {
                    ui.label(dir.display().to_string());
                    ui.separator();
                    ui.label("Dependencies · one path per line");
                    ui.text_edit_multiline(&mut self.dependencies);
                    egui::ScrollArea::vertical().show(ui, |ui| {
                        for p in self.files.clone() {
                            if ui
                                .selectable_label(
                                    self.doc.as_ref().is_some_and(|d| d.path == p),
                                    p.strip_prefix(&dir).unwrap_or(&p).display().to_string(),
                                )
                                .clicked()
                            {
                                if self.dirty() {
                                    self.output = "Save changes before switching files".into();
                                } else {
                                    match Document::open(&dir, &p) {
                                        Ok(d) => self.doc = Some(d),
                                        Err(e) => self.output = e.to_string(),
                                    }
                                }
                            }
                        }
                    });
                } else {
                    ui.label(
                        "Enter a project folder to open or a parent directory to create a mod.",
                    );
                }
            });
        egui::TopBottomPanel::bottom("console").resizable(true).default_height(220.).show(ctx,|ui|{
            ui.horizontal(|ui|{
                ui.heading(if self.failure{"Problems"}else{&self.action});
                if self.task.is_some(){ui.spinner();}
                if ui.button("History").clicked(){self.output=self.history.clone();}
                ui.label("nova");
                ui.text_edit_singleline(&mut self.terminal);
                if ui.add_enabled(self.task.is_none(),egui::Button::new("Run CLI")).clicked(){
                    let args:Vec<String>=self.terminal.split_whitespace().map(str::to_string).collect();
                    if args.first().is_some_and(|c|matches!(c.to_ascii_lowercase().as_str(),"help"|"version"|"doctor"|"validate"|"check"|"build"|"test"|"reload"|"inspect")){
                        let r=self.start("Terminal",args);self.report(r);
                    }else{self.output="Use help, version, doctor, validate, check, build, test, reload or inspect".into();}
                }
            });
            egui::ScrollArea::both().show(ui,|ui|{ui.monospace(&self.output);});
        });
        egui::CentralPanel::default().show(ctx,|ui|{
            if let Some(doc)=&mut self.doc{
                ui.horizontal(|ui|{
                    ui.strong(doc.path.display().to_string());
                    if doc.saved!=doc.text {ui.label("Modified");if ui.button("Discard edit").clicked(){doc.text.clone_from(&doc.saved);}}
                });
                egui::ScrollArea::both().show(ui,|ui|{
                    ui.add(egui::TextEdit::multiline(&mut doc.text).code_editor().desired_width(f32::INFINITY).desired_rows(30));
                });
            }else{
                ui.add_space(40.); ui.heading("Create your first mod");
                ui.label("Select an extracted MDK and a workspace directory. Choose a template and press Create.");
                ui.label("Save your edits, then run validate, build and test. RunClient requires a licensed local game.");
            }
        });
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn read_only_operations_preserve_unsaved_edits() {
        for action in ["Docs", "doctor", "Diagnostics"] {
            assert!(!saves_document(action, &[]));
        }
        assert!(!saves_document(
            "Terminal",
            &["help".into(), "build".into()]
        ));
        assert!(saves_document("Terminal", &["BUILD".into()]));
        assert!(saves_document("runClient", &[]));
    }

    #[test]
    fn document_access_stays_inside_project() -> Result<()> {
        let root = std::env::temp_dir().join(format!("studio-doc-{}", std::process::id()));
        fs::create_dir(&root)?;
        let project = root.join("project");
        fs::create_dir(&project)?;
        let file = root.join("outside.nova");
        fs::write(&file, "external")?;
        assert!(Document::open(&project, &project.join("../outside.nova")).is_err());
        let valid = project.join("main.nova");
        fs::write(&valid, "source")?;
        assert_eq!(Document::open(&project, &valid)?.text, "source");
        fs::remove_file(valid)?;
        fs::remove_file(file)?;
        fs::remove_dir(project)?;
        fs::remove_dir(root)?;
        Ok(())
    }
}
