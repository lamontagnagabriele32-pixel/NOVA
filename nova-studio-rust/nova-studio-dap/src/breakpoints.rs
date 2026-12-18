//! Breakpoint management for NOVA Debug Adapter

use std::collections::HashMap;
use std::path::PathBuf;
use std::sync::Arc;
use parking_lot::RwLock;
use dap::types::*;

#[derive(Debug, Clone)]
pub struct Breakpoint {
    pub id: usize,
    pub file: PathBuf,
    pub line: usize,
    pub condition: Option<String>,
    pub hit_condition: Option<String>,
    pub log_message: Option<String>,
    pub verified: bool,
}

pub struct BreakpointManager {
    breakpoints: Arc<RwLock<HashMap<PathBuf, Vec<Breakpoint>>>>,
    next_id: Arc<RwLock<usize>>,
}

impl BreakpointManager {
    pub fn new() -> Self {
        Self {
            breakpoints: Arc::new(RwLock::new(HashMap::new())),
            next_id: Arc::new(RwLock::new(1)),
        }
    }

    pub fn set_breakpoints(&self, file: PathBuf, breakpoints: Vec<SourceBreakpoint>) -> Vec<Breakpoint> {
        let mut bp_map = self.breakpoints.write();
        let mut next_id = self.next_id.write();

        let new_breakpoints: Vec<Breakpoint> = breakpoints.into_iter().map(|bp| {
            let id = *next_id;
            *next_id += 1;

            Breakpoint {
                id,
                file: file.clone(),
                line: bp.line as usize,
                condition: bp.condition,
                hit_condition: bp.hit_condition,
                log_message: bp.log_message,
                verified: false, // Would be set by debugger
            }
        }).collect();

        bp_map.insert(file, new_breakpoints.clone());
        new_breakpoints
    }

    pub fn get_breakpoints(&self, file: &PathBuf) -> Vec<Breakpoint> {
        self.breakpoints.read().get(file).cloned().unwrap_or_default()
    }

    pub fn get_all_breakpoints(&self) -> Vec<Breakpoint> {
        self.breakpoints.read().values().flatten().cloned().collect()
    }

    pub fn remove_breakpoints(&self, file: &PathBuf) {
        self.breakpoints.write().remove(file);
    }

    pub fn clear_all(&self) {
        self.breakpoints.write().clear();
    }

    pub fn verify_breakpoint(&self, file: &PathBuf, line: usize, verified: bool) {
        if let Some(breakpoints) = self.breakpoints.write().get_mut(file) {
            for bp in breakpoints {
                if bp.line == line {
                    bp.verified = verified;
                }
            }
        }
    }
}

impl Default for BreakpointManager {
    fn default() -> Self {
        Self::new()
    }
}