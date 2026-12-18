//! Stack trace management for NOVA Debug Adapter

use std::collections::HashMap;
use std::sync::Arc;
use parking_lot::RwLock;
use dap::types::*;

#[derive(Debug, Clone)]
pub struct StackFrame {
    pub id: usize,
    pub name: String,
    pub source: Option<Source>,
    pub line: usize,
    pub column: usize,
    pub end_line: Option<usize>,
    pub end_column: Option<usize>,
    pub module_id: Option<String>,
    pub presentation_hint: Option<String>,
}

pub struct StackTraceManager {
    frames: Arc<RwLock<HashMap<usize, Vec<StackFrame>>>>,
    next_thread_id: Arc<RwLock<usize>>,
}

impl StackTraceManager {
    pub fn new() -> Self {
        Self {
            frames: Arc::new(RwLock::new(HashMap::new())),
            next_thread_id: Arc::new(RwLock::new(1)),
        }
    }

    pub fn create_thread(&self, frames: Vec<StackFrame>) -> usize {
        let mut thread_id_counter = self.next_thread_id.write();
        let thread_id = *thread_id_counter;
        *thread_id_counter += 1;

        self.frames.write().insert(thread_id, frames);
        thread_id
    }

    pub fn get_stack_trace(&self, thread_id: usize, start_frame: usize, levels: usize) -> Vec<StackFrame> {
        if let Some(frames) = self.frames.read().get(&thread_id) {
            frames.iter()
                .skip(start_frame)
                .take(levels)
                .cloned()
                .collect()
        } else {
            vec![]
        }
    }

    pub fn get_all_threads(&self) -> Vec<Thread> {
        self.frames.read().iter().map(|(id, _frames)| {
            Thread {
                id: *id as i64,
                name: format!("Thread {}", id),
            }
        }).collect()
    }

    pub fn remove_thread(&self, thread_id: usize) {
        self.frames.write().remove(&thread_id);
    }
}

impl Default for StackTraceManager {
    fn default() -> Self {
        Self::new()
    }
}