package dev.nova.intellij

import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.ExternalAnnotator
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiFile
import dev.nova.compiler.Diagnostic
import dev.nova.compiler.NovaCompiler

/** Shows the compiler's real diagnostics (check = lex+parse+semantic analysis, no javac) in the editor. */
class NovaExternalAnnotator : ExternalAnnotator<String, List<Diagnostic>>() {
    override fun collectInformation(file: PsiFile, editor: Editor, hasErrors: Boolean): String = editor.document.text
    override fun doAnnotate(text: String): List<Diagnostic> = NovaCompiler.check("<editor>", text).diagnostics()
    override fun apply(file: PsiFile, diags: List<Diagnostic>, holder: AnnotationHolder) {
        val doc = file.viewProvider.document ?: return
        for (d in diags) {
            if (d.line() < 1 || d.line() > doc.lineCount) continue
            val start = doc.getLineStartOffset(d.line() - 1) + d.col() - 1
            val range = TextRange(start, minOf(doc.textLength, start + maxOf(1, d.length())))
            val sev = if (d.severity() == Diagnostic.Severity.ERROR) HighlightSeverity.ERROR else HighlightSeverity.WARNING
            val msg = "[" + d.code() + "] " + d.message() + (d.hint()?.let { "\n" + it } ?: "")
            holder.newAnnotation(sev, msg).range(range).create()
        }
    }
}
