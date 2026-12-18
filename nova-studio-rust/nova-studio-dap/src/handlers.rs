//! NOVA Debug Adapter Handlers

use std::sync::Arc;
use dap::requests::*;
use dap::responses::*;
use dap::types::*;
use nova_studio_core::AppState;
use anyhow::Result;

pub struct NovaDebugHandlers {
    state: Arc<AppState>,
}

impl NovaDebugHandlers {
    pub fn new(state: Arc<AppState>) -> Self {
        Self { state }
    }

    pub async fn initialize(&self, _args: InitializeArguments) -> Result<Capabilities> {
        Ok(Capabilities {
            supports_configuration_done_request: Some(true),
            supports_function_breakpoints: Some(true),
            supports_conditional_breakpoints: Some(true),
            supports_hit_conditional_breakpoints: Some(true),
            supports_evaluate_for_hovers: Some(true),
            exception_breakpoint_filters: Some(vec![]),
            supports_step_back: Some(false),
            supports_set_variable: Some(true),
            supports_goto_targets_request: Some(true),
            supports_completions_request: Some(true),
            ..Default::default()
        })
    }

    pub async fn launch(&self, _args: LaunchRequestArguments) -> Result<()> {
        // Launch debug session
        Ok(())
    }

    pub async fn attach(&self, _args: AttachRequestArguments) -> Result<()> {
        // Attach to running process
        Ok(())
    }

    pub async fn disconnect(&self, _args: DisconnectArguments) -> Result<()> {
        // Disconnect
        Ok(())
    }

    pub async fn set_breakpoints(&self, _args: SetBreakpointsArguments) -> Result<SetBreakpointsResponse> {
        Ok(SetBreakpointsResponse { breakpoints: vec![] })
    }

    pub async fn set_function_breakpoints(&self, _args: SetFunctionBreakpointsArguments) -> Result<SetFunctionBreakpointsResponse> {
        Ok(SetFunctionBreakpointsResponse { breakpoints: vec![] })
    }

    pub async fn set_exception_breakpoints(&self, _args: SetExceptionBreakpointsArguments) -> Result<()> {
        Ok(())
    }

    pub async fn continue_(&self, _args: ContinueArguments) -> Result<ContinueResponse> {
        Ok(ContinueResponse { all_threads_continued: Some(true) })
    }

    pub async fn next(&self, _args: NextArguments) -> Result<()> {
        Ok(())
    }

    pub async fn step_in(&self, _args: StepInArguments) -> Result<()> {
        Ok(())
    }

    pub async fn step_out(&self, _args: StepOutArguments) -> Result<()> {
        Ok(())
    }

    pub async fn pause(&self, _args: PauseArguments) -> Result<()> {
        Ok(())
    }

    pub async fn stack_trace(&self, _args: StackTraceArguments) -> Result<StackTraceResponse> {
        Ok(StackTraceResponse { stack_frames: vec![], total_frames: Some(0) })
    }

    pub async fn scopes(&self, _args: ScopesArguments) -> Result<ScopesResponse> {
        Ok(ScopesResponse { scopes: vec![] })
    }

    pub async fn variables(&self, _args: VariablesArguments) -> Result<VariablesResponse> {
        Ok(VariablesResponse { variables: vec![] })
    }

    pub async fn evaluate(&self, _args: EvaluateArguments) -> Result<EvaluateResponse> {
        Ok(EvaluateResponse {
            result: "".to_string(),
            variables_reference: 0,
            type_field: None,
            presentation_hint: None,
            named_variables: None,
            indexed_variables: None,
            memory_reference: None,
        })
    }

    pub async fn threads(&self) -> Result<ThreadsResponse> {
        Ok(ThreadsResponse { threads: vec![] })
    }
}