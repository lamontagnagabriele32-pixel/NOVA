package dev.nova.intellij

import com.intellij.lang.Language
import com.intellij.openapi.fileTypes.LanguageFileType
import javax.swing.Icon

object NovaLanguage : Language("Nova")

class NovaFileType private constructor() : LanguageFileType(NovaLanguage) {
    override fun getName() = "Nova"
    override fun getDescription() = "Nova mod source"
    override fun getDefaultExtension() = "nova"
    override fun getIcon(): Icon? = null
    companion object { @JvmField val INSTANCE = NovaFileType() }
}
