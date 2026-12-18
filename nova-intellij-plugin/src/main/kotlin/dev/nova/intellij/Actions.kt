package dev.nova.intellij

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.OSProcessHandler
import com.intellij.execution.process.ProcessEvent
import com.intellij.execution.process.ProcessAdapter
import com.intellij.ide.BrowserUtil
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import dev.nova.devtools.Project as NovaProject
import dev.nova.devtools.ReloadService
import java.nio.file.Paths

private fun notify(p: Project?, text: String, type: NotificationType) {
    // NOTE: requires a notificationGroup registered in plugin.xml for production use; omitted in this unverified draft.
    println("[Nova] $text")
}

class ReloadModAction : AnAction() {
    override fun actionPerformed(e: AnActionEvent) {
        val base = e.project?.basePath ?: return
        ApplicationManager.getApplication().executeOnPooledThread {
            val outcome = try { ReloadService.reloadOnce(NovaProject.open(Paths.get(base)), 15000) }
                          catch (ex: NovaProject.ProjectException) { null.also { notify(e.project, ex.message ?: "invalid project", NotificationType.ERROR) } }
            if (outcome != null) notify(e.project, outcome.message(), if (outcome.applied()) NotificationType.INFORMATION else NotificationType.WARNING)
        }
    }
}

/** Starts the simulated dev host (dev.nova.devtools.DevHost). It is NOT a Minecraft client. */
class RunDevHostAction : AnAction() {
    override fun actionPerformed(e: AnActionEvent) {
        val base = e.project?.basePath ?: return
        val cp = System.getProperty("java.class.path")
        val cmd = GeneralCommandLine(Paths.get(System.getProperty("java.home"), "bin", "java").toString(), "-cp", cp, "dev.nova.devtools.DevHost", "--auto-join", base)
        val h = OSProcessHandler(cmd)
        h.addProcessListener(object : ProcessAdapter() { override fun onTextAvailable(ev: ProcessEvent, k: com.intellij.openapi.util.Key<*>) { print(ev.text) } })
        h.startNotify()
    }
}

class OpenWikiAction : AnAction() {
    override fun actionPerformed(e: AnActionEvent) {
        val base = e.project?.basePath ?: return
        BrowserUtil.browse(Paths.get(base, "wiki", "Home.md").toUri())
    }
}
