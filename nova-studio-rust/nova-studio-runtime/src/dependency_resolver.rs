//! Dependency resolver for NOVA mods

use std::collections::{HashMap, HashSet};
use std::path::PathBuf;
use serde::{Deserialize, Serialize};
use tracing::{debug, warn};
use anyhow::Result;
use nova_studio_core::NovaMod;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DependencyGraph {
    pub nodes: HashMap<String, DependencyNode>,
    pub edges: Vec<DependencyEdge>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DependencyNode {
    pub id: String,
    pub name: String,
    pub version: String,
    pub path: Option<PathBuf>,
    pub required_version: Option<String>,
    pub is_optional: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DependencyEdge {
    pub from: String,
    pub to: String,
    pub edge_type: DependencyType,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum DependencyType {
    Required,
    Optional,
    Embedded,
    Provided,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ResolvedDependency {
    pub node: DependencyNode,
    pub resolved_version: String,
    pub path: PathBuf,
    pub transitive_deps: Vec<String>,
    pub conflicts: Vec<DependencyConflict>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DependencyConflict {
    pub dependency_id: String,
    pub required_version: String,
    pub found_version: String,
    pub severity: ConflictSeverity,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum ConflictSeverity {
    Error,
    Warning,
    Info,
}

pub struct DependencyResolver {
    graph: DependencyGraph,
    available_mods: HashMap<String, Vec<DependencyNode>>, // id -> versions
}

impl DependencyResolver {
    pub fn new() -> Self {
        Self {
            graph: DependencyGraph {
                nodes: HashMap::new(),
                edges: Vec::new(),
            },
            available_mods: HashMap::new(),
        }
    }

    pub fn add_mod(&mut self, mod_info: &NovaMod) {
        let node = DependencyNode {
            id: mod_info.id.clone(),
            name: mod_info.name.clone(),
            version: mod_info.version.clone(),
            path: Some(PathBuf::from(&mod_info.path)),
            required_version: None,
            is_optional: false,
        };

        let node_for_available = node.clone();

        self.graph.nodes.insert(mod_info.id.clone(), node);

        // Add to available mods
        self.available_mods
            .entry(mod_info.id.clone())
            .or_default()
            .push(node_for_available);
    }

    pub fn add_dependency(&mut self, from: String, to: String, dep_type: DependencyType) {
        let edge = DependencyEdge {
            from,
            to,
            edge_type: dep_type,
        };
        self.graph.edges.push(edge);
    }

    pub fn add_available_mod(&mut self, mod_info: DependencyNode) {
        self.available_mods
            .entry(mod_info.id.clone())
            .or_default()
            .push(mod_info);
    }

    pub fn resolve(&self, root_mod_id: &str) -> Result<Vec<ResolvedDependency>> {
        let mut resolved = Vec::new();
        let mut visited = HashSet::new();
        let mut conflicts = Vec::new();

        self.resolve_recursive(root_mod_id, &mut resolved, &mut visited, &mut conflicts)?;

        // Check for conflicts
        for conflict in &conflicts {
            match conflict.severity {
                ConflictSeverity::Error => {
                    return Err(anyhow::anyhow!(
                        "Dependency conflict: {} requires {} but found {}",
                        conflict.dependency_id,
                        conflict.required_version,
                        conflict.found_version
                    ));
                }
                ConflictSeverity::Warning => {
                    warn!(
                        "Dependency conflict (warning): {} requires {} but found {}",
                        conflict.dependency_id,
                        conflict.required_version,
                        conflict.found_version
                    );
                }
                ConflictSeverity::Info => {
                    debug!(
                        "Dependency info: {} requires {} but found {}",
                        conflict.dependency_id,
                        conflict.required_version,
                        conflict.found_version
                    );
                }
            }
        }

        Ok(resolved)
    }

    fn resolve_recursive(
        &self,
        mod_id: &str,
        resolved: &mut Vec<ResolvedDependency>,
        visited: &mut HashSet<String>,
        conflicts: &mut Vec<DependencyConflict>,
    ) -> Result<()> {
        if visited.contains(mod_id) {
            return Ok(());
        }

        visited.insert(mod_id.to_string());

        // Find node
        let node = self.graph.nodes.get(mod_id)
            .ok_or_else(|| anyhow::anyhow!("Mod not found in graph: {}", mod_id))?;

        // Find best matching version
        let (resolved_version, path) = self.find_best_version(mod_id, node)?;

        // Check version compatibility
        if let Some(req_version) = &node.required_version {
            if !self.version_satisfies(&resolved_version, req_version) {
                conflicts.push(DependencyConflict {
                    dependency_id: mod_id.to_string(),
                    required_version: req_version.clone(),
                    found_version: resolved_version.clone(),
                    severity: ConflictSeverity::Error,
                });
            }
        }

        // Find transitive dependencies
        let mut transitive = Vec::new();
        for edge in &self.graph.edges {
            if edge.from == mod_id && edge.edge_type == DependencyType::Required {
                transitive.push(edge.to.clone());
            }
        }

        // Recursively resolve dependencies
        for dep_id in &transitive {
            self.resolve_recursive(dep_id, resolved, visited, conflicts)?;
        }

        resolved.push(ResolvedDependency {
            node: node.clone(),
            resolved_version,
            path,
            transitive_deps: transitive,
            conflicts: Vec::new(), // Would be populated from conflicts
        });

        Ok(())
    }

    fn find_best_version(&self, mod_id: &str, node: &DependencyNode) -> Result<(String, PathBuf)> {
        // If we have a path from the node, use that
        if let Some(path) = &node.path {
            return Ok((node.version.clone(), path.clone()));
        }

        // Otherwise look in available mods
        if let Some(versions) = self.available_mods.get(mod_id) {
            // Sort by version (descending) and pick highest compatible
            let mut sorted = versions.clone();
            sorted.sort_by(|a, b| self.compare_versions(&b.version, &a.version));

            if let Some(best) = sorted.first() {
                return Ok((best.version.clone(), best.path.clone().unwrap_or_default()));
            }
        }

        Err(anyhow::anyhow!("No version found for mod: {}", mod_id))
    }

    fn version_satisfies(&self, version: &str, requirement: &str) -> bool {
        // Simplified version checking
        // In real implementation, would use semver
        if requirement.starts_with('^') {
            // Compatible with version (same major)
            let req_major = requirement[1..].split('.').next().unwrap_or("");
            let ver_major = version.split('.').next().unwrap_or("");
            req_major == ver_major
        } else if requirement.starts_with('~') {
            // Compatible with version (same minor)
            let req_parts: Vec<&str> = requirement[1..].split('.').collect();
            let ver_parts: Vec<&str> = version.split('.').collect();
            req_parts.get(0) == ver_parts.get(0) && req_parts.get(1) == ver_parts.get(1)
        } else {
            // Exact match
            version == requirement
        }
    }

    fn compare_versions(&self, a: &str, b: &str) -> std::cmp::Ordering {
        // Simple version comparison
        let a_parts: Vec<u32> = a.split('.').filter_map(|s| s.parse().ok()).collect();
        let b_parts: Vec<u32> = b.split('.').filter_map(|s| s.parse().ok()).collect();

        for (a, b) in a_parts.iter().zip(b_parts.iter()) {
            match a.cmp(b) {
                std::cmp::Ordering::Equal => continue,
                other => return other,
            }
        }

        a_parts.len().cmp(&b_parts.len())
    }

    pub fn detect_circular_dependencies(&self) -> Vec<Vec<String>> {
        let mut cycles = Vec::new();
        let mut visited = HashSet::new();
        let mut rec_stack = HashSet::new();
        let mut path = Vec::new();

        for node_id in self.graph.nodes.keys() {
            if !visited.contains(node_id) {
                self.dfs_cycle_detection(node_id, &mut visited, &mut rec_stack, &mut path, &mut cycles);
            }
        }

        cycles
    }

    fn dfs_cycle_detection(
        &self,
        node_id: &str,
        visited: &mut HashSet<String>,
        rec_stack: &mut HashSet<String>,
        path: &mut Vec<String>,
        cycles: &mut Vec<Vec<String>>,
    ) {
        visited.insert(node_id.to_string());
        rec_stack.insert(node_id.to_string());
        path.push(node_id.to_string());

        for edge in &self.graph.edges {
            if edge.from == node_id && edge.edge_type == DependencyType::Required {
                if !visited.contains(&edge.to) {
                    self.dfs_cycle_detection(&edge.to, visited, rec_stack, path, cycles);
                } else if rec_stack.contains(&edge.to) {
                    // Found cycle
                    if let Some(idx) = path.iter().position(|n| n == &edge.to) {
                        cycles.push(path[idx..].to_vec());
                    }
                }
            }
        }

        rec_stack.remove(node_id);
        path.pop();
    }

    pub fn get_load_order(&self, root_mod_id: &str) -> Result<Vec<String>> {
        let mut order = Vec::new();
        let mut visited = HashSet::new();
        let mut temp_visited = HashSet::new();

        self.topological_sort(root_mod_id, &mut order, &mut visited, &mut temp_visited)?;

        order.reverse();
        Ok(order)
    }

    fn topological_sort(
        &self,
        node_id: &str,
        order: &mut Vec<String>,
        visited: &mut HashSet<String>,
        temp_visited: &mut HashSet<String>,
    ) -> Result<()> {
        if temp_visited.contains(node_id) {
            return Err(anyhow::anyhow!("Circular dependency detected involving: {}", node_id));
        }

        if visited.contains(node_id) {
            return Ok(());
        }

        temp_visited.insert(node_id.to_string());

        for edge in &self.graph.edges {
            if edge.from == node_id && edge.edge_type == DependencyType::Required {
                self.topological_sort(&edge.to, order, visited, temp_visited)?;
            }
        }

        temp_visited.remove(node_id);
        visited.insert(node_id.to_string());
        order.push(node_id.to_string());

        Ok(())
    }
}

impl Default for DependencyResolver {
    fn default() -> Self {
        Self::new()
    }
}