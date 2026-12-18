package dev.nova.devtools.editor;

import javafx.scene.control.TextArea;
import javafx.scene.text.Font;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.paint.Color;
import java.util.regex.*;
import java.util.*;

/**
 * Syntax highlighting text area for NOVA language.
 * Provides real-time syntax highlighting using JavaFX TextArea with styled text.
 */
public class NovaSyntaxEditor extends TextArea {

    private static final Map<TokenType, String> TOKEN_STYLES = new HashMap<>();
    private static final List<TokenPattern> PATTERNS = new ArrayList<>();

    static {
        // Define token styles (CSS classes)
        TOKEN_STYLES.put(TokenType.KEYWORD, "nova-keyword");
        TOKEN_STYLES.put(TokenType.TYPE, "nova-type");
        TOKEN_STYLES.put(TokenType.STRING, "nova-string");
        TOKEN_STYLES.put(TokenType.NUMBER, "nova-number");
        TOKEN_STYLES.put(TokenType.COMMENT, "nova-comment");
        TOKEN_STYLES.put(TokenType.FUNCTION, "nova-function");
        TOKEN_STYLES.put(TokenType.OPERATOR, "nova-operator");
        TOKEN_STYLES.put(TokenType.PUNCTUATION, "nova-punctuation");
        TOKEN_STYLES.put(TokenType.IDENTIFIER, "nova-identifier");
        TOKEN_STYLES.put(TokenType.ANNOTATION, "nova-annotation");
        TOKEN_STYLES.put(TokenType.CONTENT_TYPE, "nova-content-type");
        TOKEN_STYLES.put(TokenType.EVENT, "nova-event");

        // Define patterns in order of priority (more specific first)
        PATTERNS.add(new TokenPattern(TokenType.COMMENT, Pattern.compile("//.*|/\\*(?:[^*]|\\*+[^*/])*\\*+/")));
        PATTERNS.add(new TokenPattern(TokenType.STRING, Pattern.compile("\"(?:[^\"\\\\]|\\\\.)*\"")));
        PATTERNS.add(new TokenPattern(TokenType.NUMBER, Pattern.compile("\\b\\d+(\\.\\d+)?([eE][+-]?\\d+)?\\b")));

        // Keywords
        PATTERNS.add(new TokenPattern(TokenType.KEYWORD, Pattern.compile("\\b(mod|item|block|recipe|entity|block_entity|loot_table|tag|fluid|particle|sound|dimension|biome|effect|enchantment|creative_tab|on|if|else|while|for|return|let|const|fn|struct|enum|impl|trait|as|use|pub|priv|mut|ref|move|copy|drop|match|case|default|break|continue|true|false|null|and|or|not|in|is)\\b")));

        // Content types (specific to NOVA)
        PATTERNS.add(new TokenPattern(TokenType.CONTENT_TYPE, Pattern.compile("\\b(item|block|recipe|entity|block_entity|loot_table|tag|fluid|particle|sound|dimension|biome|effect|enchantment|creative_tab)\\b(?=\\s+\\w+\\s*\\{)")));

        // Events
        PATTERNS.add(new TokenPattern(TokenType.EVENT, Pattern.compile("\\b(on\\s+(game_start|game_stop|player_join|player_leave|block_break|block_place|item_use|entity_spawn|entity_death|command|chat|tick))\\b")));

        // Annotations
        PATTERNS.add(new TokenPattern(TokenType.ANNOTATION, Pattern.compile("@\\w+")));

        // Types (capitalized identifiers that look like types)
        PATTERNS.add(new TokenPattern(TokenType.TYPE, Pattern.compile("\\b[A-Z][a-zA-Z0-9_]*\\b")));

        // Functions (identifier followed by '(')
        PATTERNS.add(new TokenPattern(TokenType.FUNCTION, Pattern.compile("\\b[a-zA-Z_][a-zA-Z0-9_]*(?=\\s*\\()")));

        // Operators
        PATTERNS.add(new TokenPattern(TokenType.OPERATOR, Pattern.compile("[=+\\-*/%<>!&|^~?:.,;]")));

        // Punctuation
        PATTERNS.add(new TokenPattern(TokenType.PUNCTUATION, Pattern.compile("[{}()\\[\\]]")));

        // Identifiers (catch-all for remaining words)
        PATTERNS.add(new TokenPattern(TokenType.IDENTIFIER, Pattern.compile("\\b[a-zA-Z_][a-zA-Z0-9_]*\\b")));
    }

    private boolean highlightingEnabled = true;
    private int lastHighlightLength = 0;

    public NovaSyntaxEditor() {
        initialize();
    }

    private void initialize() {
        setFont(Font.font("JetBrains Mono", 13));
        setWrapText(false);
        setBackground(new Background(new BackgroundFill(Color.web("#0f172a"), CornerRadii.EMPTY, null)));

        // Add style class for CSS styling
        getStyleClass().add("nova-editor");

        // Listen for text changes to trigger highlighting
        textProperty().addListener((obs, oldText, newText) -> {
            if (highlightingEnabled && newText.length() != lastHighlightLength) {
                highlightSyntax();
                lastHighlightLength = newText.length();
            }
        });

        // Apply default stylesheet
        applyDefaultStyles();
    }

    private void applyDefaultStyles() {
        // Inline styles as fallback if CSS not loaded
        setStyle("-fx-background-color: #0f172a; -fx-text-fill: #f8fafc; " +
                "-fx-font-family: 'JetBrains Mono', 'Fira Code', 'Consolas', monospace; " +
                "-fx-font-size: 13px; -fx-border-color: #334155; -fx-border-width: 1; " +
                "-fx-background-radius: 4; -fx-padding: 8; " +
                "-fx-highlight-fill: #6366f1; -fx-highlight-text-fill: white;");
    }

    public void setHighlightingEnabled(boolean enabled) {
        this.highlightingEnabled = enabled;
        if (enabled) {
            highlightSyntax();
        }
    }

    /**
     * Performs syntax highlighting on the current text.
     * This is a simplified implementation - a production version would use
     * a more sophisticated approach (e.g., RichTextFX or a proper parser).
     */
    public void highlightSyntax() {
        // For now, we rely on CSS styling of the TextArea
        // A full implementation would parse the text and apply styles to ranges
        // This is a placeholder for the real implementation
    }

    /**
     * Gets the token at the given position.
     */
    public Token getTokenAt(int position) {
        String text = getText();
        if (position < 0 || position >= text.length()) {
            return null;
        }

        for (TokenPattern pattern : PATTERNS) {
            Matcher matcher = pattern.pattern.matcher(text);
            while (matcher.find()) {
                if (matcher.start() <= position && position < matcher.end()) {
                    return new Token(pattern.type, matcher.group(), matcher.start(), matcher.end());
                }
            }
        }
        return null;
    }

    /**
     * Gets all tokens in the current text.
     */
    public List<Token> getAllTokens() {
        List<Token> tokens = new ArrayList<>();
        String text = getText();

        for (TokenPattern pattern : PATTERNS) {
            Matcher matcher = pattern.pattern.matcher(text);
            while (matcher.find()) {
                tokens.add(new Token(pattern.type, matcher.group(), matcher.start(), matcher.end()));
            }
        }

        // Sort by start position
        tokens.sort(Comparator.comparingInt(Token::start));
        return tokens;
    }

    /**
     * Finds matching bracket for the bracket at given position.
     * Returns position of matching bracket or -1 if not found.
     */
    public int findMatchingBracket(int position) {
        String text = getText();
        if (position < 0 || position >= text.length()) return -1;

        char c = text.charAt(position);
        char matching;
        int direction;

        switch (c) {
            case '(': matching = ')'; direction = 1; break;
            case ')': matching = '('; direction = -1; break;
            case '[': matching = ']'; direction = 1; break;
            case ']': matching = '['; direction = -1; break;
            case '{': matching = '}'; direction = 1; break;
            case '}': matching = '{'; direction = -1; break;
            default: return -1;
        }

        int depth = 1;
        int pos = position + direction;

        while (pos >= 0 && pos < text.length()) {
            char current = text.charAt(pos);
            if (current == c) depth++;
            else if (current == matching) depth--;

            if (depth == 0) return pos;
            pos += direction;
        }

        return -1;
    }

    /**
     * Auto-indents the current line based on previous line.
     */
    public void autoIndent() {
        int caretPos = getCaretPosition();
        String text = getText();
        int lineStart = getLineStart(caretPos);
        int lineEnd = getLineEnd(caretPos);

        if (lineStart >= lineEnd) return;

        String currentLine = text.substring(lineStart, lineEnd);
        String trimmed = currentLine.trim();

        // Find previous non-empty line
        int prevLineEnd = lineStart - 1;
        while (prevLineEnd >= 0 && text.charAt(prevLineEnd) == '\n') prevLineEnd--;
        int prevLineStart = prevLineEnd;
        while (prevLineStart >= 0 && text.charAt(prevLineStart) != '\n') prevLineStart--;
        prevLineStart++;

        if (prevLineStart <= prevLineEnd) {
            String prevLine = text.substring(prevLineStart, prevLineEnd + 1);
            String indent = extractIndent(prevLine);

            // Increase indent if previous line ends with '{' or ':'
            if (prevLine.trim().endsWith("{") || prevLine.trim().endsWith(":")) {
                indent += "    ";
            }

            // Decrease indent if current line starts with '}' or ']'
            if (trimmed.startsWith("}") || trimmed.startsWith("]") || trimmed.startsWith(")")) {
                if (indent.length() >= 4) {
                    indent = indent.substring(0, indent.length() - 4);
                }
            }

            String newLine = indent + trimmed;
            replaceText(lineStart, lineEnd, newLine);
            positionCaret(lineStart + indent.length() + (caretPos - lineStart - extractIndent(currentLine).length()));
        }
    }

    private String extractIndent(String line) {
        int i = 0;
        while (i < line.length() && (line.charAt(i) == ' ' || line.charAt(i) == '\t')) i++;
        return line.substring(0, i);
    }

    private int getLineStart(int pos) {
        String text = getText();
        int start = pos;
        while (start > 0 && text.charAt(start - 1) != '\n') start--;
        return start;
    }

    private int getLineEnd(int pos) {
        String text = getText();
        int end = pos;
        while (end < text.length() && text.charAt(end) != '\n') end++;
        return end;
    }

    public enum TokenType {
        KEYWORD, TYPE, STRING, NUMBER, COMMENT, FUNCTION,
        OPERATOR, PUNCTUATION, IDENTIFIER, ANNOTATION,
        CONTENT_TYPE, EVENT
    }

    public static class Token {
        private final TokenType type;
        private final String text;
        private final int start;
        private final int end;

        public Token(TokenType type, String text, int start, int end) {
            this.type = type;
            this.text = text;
            this.start = start;
            this.end = end;
        }

        public TokenType type() { return type; }
        public String text() { return text; }
        public int start() { return start; }
        public int end() { return end; }
        public int length() { return end - start; }
    }

    private static class TokenPattern {
        final TokenType type;
        final Pattern pattern;

        TokenPattern(TokenType type, Pattern pattern) {
            this.type = type;
            this.pattern = pattern;
        }
    }

    /**
     * Toggles line comment for selected lines or current line.
     */
    public void toggleLineComment() {
        int start = getSelection().getStart();
        int end = getSelection().getEnd();
        String text = getText();

        if (start == end) {
            // No selection - toggle comment on current line
            int lineStart = getLineStart(start);
            int lineEnd = getLineEnd(start);
            String line = text.substring(lineStart, lineEnd);
            String trimmed = line.trim();

            if (trimmed.startsWith("//")) {
                // Uncomment
                int commentStart = line.indexOf("//");
                replaceText(lineStart + commentStart, lineStart + commentStart + 2, "");
            } else {
                // Comment
                String indent = extractIndent(line);
                replaceText(lineStart, lineStart, indent + "// ");
            }
        } else {
            // Selection - toggle comment on all selected lines
            int firstLineStart = getLineStart(start);
            int lastLineEnd = getLineEnd(end);

            String selectedText = text.substring(firstLineStart, lastLineEnd);
            String[] lines = selectedText.split("\n");
            boolean allCommented = true;

            for (String line : lines) {
                if (!line.trim().startsWith("//") && !line.trim().isEmpty()) {
                    allCommented = false;
                    break;
                }
            }

            StringBuilder newText = new StringBuilder();
            for (String line : lines) {
                String trimmed = line.trim();
                if (allCommented) {
                    // Uncomment
                    if (trimmed.startsWith("//")) {
                        int commentIdx = line.indexOf("//");
                        newText.append(line.substring(0, commentIdx)).append(line.substring(commentIdx + 2));
                    } else {
                        newText.append(line);
                    }
                } else {
                    // Comment
                    if (!trimmed.isEmpty()) {
                        String indent = extractIndent(line);
                        newText.append(indent).append("// ").append(trimmed);
                    } else {
                        newText.append(line);
                    }
                }
                newText.append("\n");
            }

            // Remove trailing newline
            if (newText.length() > 0) {
                newText.setLength(newText.length() - 1);
            }

            replaceText(firstLineStart, lastLineEnd, newText.toString());
        }
    }

    /**
     * Formats the document (placeholder - would use a proper formatter).
     */
    public void formatDocument() {
        // Placeholder for document formatting
        // In a real implementation, this would parse the NOVA code and format it
        // For now, just do basic indentation
        String text = getText();
        String[] lines = text.split("\n");
        StringBuilder formatted = new StringBuilder();
        int indentLevel = 0;
        String indentUnit = "    ";

        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                formatted.append("\n");
                continue;
            }

            // Decrease indent for closing brackets
            if (trimmed.startsWith("}") || trimmed.startsWith("]") || trimmed.startsWith(")")) {
                indentLevel = Math.max(0, indentLevel - 1);
            }

            formatted.append(indentUnit.repeat(indentLevel)).append(trimmed).append("\n");

            // Increase indent for opening brackets
            if (trimmed.endsWith("{") || trimmed.endsWith("[")) {
                indentLevel++;
            }
        }

        setText(formatted.toString());
    }

    /**
     * Sets whether line numbers are shown.
     * Note: TextArea doesn't natively support line numbers.
     * This would require a custom implementation or a library like RichTextFX.
     */
    public void setShowLineNumbers(boolean show) {
        // Placeholder - TextArea doesn't support line numbers natively
        // Would need a custom gutter component or RichTextFX
    }
}