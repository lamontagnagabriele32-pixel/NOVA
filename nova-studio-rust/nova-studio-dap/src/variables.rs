//! Variable management for NOVA Debug Adapter

use std::collections::HashMap;
use std::sync::Arc;
use parking_lot::RwLock;

#[derive(Debug, Clone)]
pub struct Variable {
    pub name: String,
    pub value: String,
    pub type_: Option<String>,
    pub variables_reference: usize,
    pub named_variables: Option<usize>,
    pub indexed_variables: Option<usize>,
    pub memory_reference: Option<String>,
    pub evaluate_name: Option<String>,
}

pub struct VariableManager {
    variables: Arc<RwLock<HashMap<usize, Vec<Variable>>>>,
    next_ref: Arc<RwLock<usize>>,
}

impl VariableManager {
    pub fn new() -> Self {
        Self {
            variables: Arc::new(RwLock::new(HashMap::new())),
            next_ref: Arc::new(RwLock::new(1)),
        }
    }

    pub fn create_scope(&self, variables: Vec<Variable>) -> usize {
        let mut ref_counter = self.next_ref.write();
        let ref_id = *ref_counter;
        *ref_counter += 1;

        self.variables.write().insert(ref_id, variables);
        ref_id
    }

    pub fn get_variables(&self, variables_reference: usize) -> Vec<Variable> {
        self.variables.read().get(&variables_reference).cloned().unwrap_or_default()
    }

    pub fn set_variable(&self, variables_reference: usize, name: &str, value: &str) -> bool {
        if let Some(vars) = self.variables.write().get_mut(&variables_reference) {
            for var in vars {
                if var.name == name {
                    var.value = value.to_string();
                    return true;
                }
            }
        }
        false
    }

    pub fn remove_scope(&self, variables_reference: usize) {
        self.variables.write().remove(&variables_reference);
    }
}

impl Default for VariableManager {
    fn default() -> Self {
        Self::new()
    }
}