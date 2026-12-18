//! NOVA Studio Runtime Integration
//! Provides integration with the NOVA runtime (mod loader, dependency resolver, etc.)

pub mod mod_loader;
pub mod dependency_resolver;
pub mod live_patch;
pub mod mod_context;
pub mod version_catalog;

pub use mod_loader::{ModLoader, ModLoaderConfig, LoadedMod};
pub use dependency_resolver::{DependencyResolver, DependencyGraph, ResolvedDependency};
pub use live_patch::{LivePatchServer, LivePatchConfig, PatchStatus};
pub use mod_context::{ModContext, ModContextConfig};
pub use version_catalog::{VersionCatalog, VersionEntry};