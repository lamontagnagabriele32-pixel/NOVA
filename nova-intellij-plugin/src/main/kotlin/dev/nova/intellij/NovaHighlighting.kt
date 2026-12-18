package dev.nova.intellij

import com.intellij.lexer.LexerBase
import com.intellij.lexer.Lexer
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors as C
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.fileTypes.SyntaxHighlighterBase
import com.intellij.openapi.fileTypes.SyntaxHighlighterFactory
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.TokenType
import com.intellij.psi.tree.IElementType
import dev.nova.compiler.Diagnostic
import dev.nova.compiler.Lexer as NovaLexer
import dev.nova.compiler.Token
import dev.nova.compiler.TokenKind

class NovaTokenType(name: String) : IElementType(name, NovaLanguage)
object NovaTokens {
    val KEYWORD = NovaTokenType("KEYWORD"); val IDENT = NovaTokenType("IDENT"); val NUMBER = NovaTokenType("NUMBER")
    val STRING = NovaTokenType("STRING"); val SYMBOL = NovaTokenType("SYMBOL"); val COMMENT = NovaTokenType("COMMENT")
}

/** Adapts the real Nova lexer (same one the compiler uses, with trivia enabled) to IntelliJ's incremental lexer API. */
class NovaLexerAdapter : LexerBase() {
    private var buf: CharSequence = ""; private var end = 0
    private var toks: List<Token> = emptyList(); private var idx = 0
    override fun start(buffer: CharSequence, startOffset: Int, endOffset: Int, initialState: Int) {
        buf = buffer; end = endOffset
        toks = NovaLexer("<ide>", buffer.subSequence(startOffset, endOffset).toString(), ArrayList<Diagnostic>(), true).lex()
            .filter { it.kind() != TokenKind.EOF }
        idx = 0
    }
    override fun getState() = 0
    override fun getTokenType(): IElementType? {
        if (idx >= toks.size) return null
        return when (toks[idx].kind()) {
            TokenKind.KEYWORD -> NovaTokens.KEYWORD; TokenKind.IDENT -> NovaTokens.IDENT
            TokenKind.INT, TokenKind.FLOAT -> NovaTokens.NUMBER; TokenKind.STRING -> NovaTokens.STRING
            TokenKind.SYMBOL -> NovaTokens.SYMBOL; TokenKind.COMMENT -> NovaTokens.COMMENT
            TokenKind.WHITESPACE -> TokenType.WHITE_SPACE; else -> TokenType.BAD_CHARACTER
        }
    }
    override fun getTokenStart() = toks[idx].offset()
    override fun getTokenEnd() = toks[idx].offset() + toks[idx].length()
    override fun advance() { idx++ }
    override fun getBufferSequence() = buf
    override fun getBufferEnd() = end
}

class NovaSyntaxHighlighter : SyntaxHighlighterBase() {
    override fun getHighlightingLexer(): Lexer = NovaLexerAdapter()
    override fun getTokenHighlights(t: IElementType?): Array<TextAttributesKey> = when (t) {
        NovaTokens.KEYWORD -> arrayOf(C.KEYWORD); NovaTokens.STRING -> arrayOf(C.STRING)
        NovaTokens.NUMBER -> arrayOf(C.NUMBER); NovaTokens.COMMENT -> arrayOf(C.LINE_COMMENT)
        TokenType.BAD_CHARACTER -> arrayOf(com.intellij.openapi.editor.HighlighterColors.BAD_CHARACTER)
        else -> emptyArray()
    }
}
class NovaSyntaxHighlighterFactory : SyntaxHighlighterFactory() {
    override fun getSyntaxHighlighter(project: Project?, virtualFile: VirtualFile?) = NovaSyntaxHighlighter()
}
