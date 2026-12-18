//! Syntax highlighting for NOVA language using syntect

use syntect::parsing::{SyntaxSet, SyntaxSetBuilder, SyntaxDefinition, SyntaxReference};
use syntect::highlighting::{ThemeSet, Style};
use syntect::easy::HighlightLines;
use syntect::util::LinesWithEndings;
use std::sync::Arc;
use parking_lot::RwLock;

/// NOVA language syntax definition
pub const NOVA_SYNTAX: &str = r#"
name: NOVA
scopeName: source.nova
fileTypes: [nova]
injectionSelector: L:source.nova - comment - string

variables:
  # Content types
  contentType: '(mod|fn|on|command|item|block|entity|biome|dimension|particle|sound|recipe|loot|advancement|structure|tag|data|function|predicate|damage|enchantment|potion|villager)'

  # Keywords
  keyword: '(as|import|from|export|public|private|protected|static|final|abstract|interface|extends|implements|super|this|new|return|if|else|for|while|do|switch|case|default|break|continue|try|catch|finally|throw|throws|instanceof|typeof|null|true|false|var|val|const|let|function|class|enum|annotation|record|sealed|non-sealed|permits|yield|await|async|synchronized|volatile|transient|native|strictfp|assert|package|module|requires|provides|uses|opens|exports|to|with|where|when|then|end)'

  # Types
  type: '(String|Int|Float|Bool|Void|List|Map|Set|Optional|ItemStack|BlockState|EntityType|Player|World|Block|Item|Entity|CommandSender|Server|Plugin|Configuration|ResourceLocation|Identifier|UUID|Position|Vector3|Vector2|NBT|CompoundTag|ListTag|ByteTag|ShortTag|IntTag|LongTag|FloatTag|DoubleTag|StringTag|IntArrayTag|LongArrayTag)'

  # Annotations
  annotation: '(@EventHandler|@Command|@Permission|@TabComplete|@Config|@Persistent|@Transient|@Inject|@Autowired|@Qualifier|@Primary|@Conditional|@Profile|@Value|@PropertySource|@ConfigurationProperties|@EnableConfigurationProperties|@ConfigurationPropertiesScan|@Import|@ImportResource|@PropertySource|@PropertySources|@Component|@Service|@Repository|@Controller|@RestController|@RequestMapping|@GetMapping|@PostMapping|@PutMapping|@DeleteMapping|@PatchMapping|@ExceptionHandler|@InitBinder|@ModelAttribute|@SessionAttributes|@CrossOrigin|@RequestBody|@ResponseBody|@RequestParam|@PathVariable|@RequestHeader|@CookieValue|@SessionAttribute|@RequestAttribute|@MatrixVariable|@Valid|@Validated|@DateTimeFormat|@NumberFormat|@JsonView|@JsonProperty|@JsonIgnore|@JsonFormat|@JsonDeserialize|@JsonSerialize|@JsonCreator|@JsonValue|@JsonAnyGetter|@JsonAnySetter|@JsonTypeInfo|@JsonSubTypes|@JsonIdentityInfo|@JsonManagedReference|@JsonBackReference|@JsonIdentityReference|@JsonSetter|@JsonGetter|@JsonUnwrapped|@JsonAlias|@JsonPropertyOrder|@JsonRootName|@JsonIgnoreProperties|@JsonInclude|@JsonAutoDetect|@JsonFilter|@JsonPOJOBuilder|@JsonBuilder|@JsonEnumDefaultValue|@JsonPropertyDescription|@JsonClassDescription)'

contexts:
  main:
    # Comments
    - match: '//.*$'
      scope: comment.line.double-slash.nova
    - begin: '/\*'
      end: '\*/'
      scope: comment.block.nova

    # Strings
    - begin: '"'
      end: '"'
      scope: string.quoted.double.nova
      patterns:
        - include: '#string-escapes'
    - begin: "'"
      end: "'"
      scope: string.quoted.single.nova
      patterns:
        - include: '#string-escapes'
    - begin: '"""'
      end: '"""'
      scope: string.quoted.triple.nova
      patterns:
        - include: '#string-escapes'
    - begin: "'''"
      end: "'''"
      scope: string.quoted.triple.nova
      patterns:
        - include: '#string-escapes'

    # String templates
    - match: '\$\{'
      scope: punctuation.definition.template-expression.begin.nova
      push:
        - meta_scope: template.expression.nova
        - match: '\}'
          scope: punctuation.definition.template-expression.end.nova
          pop: true
        - include: main

    # Numbers
    - match: '\b\d+\.\d+([eE][+-]?\d+)?[fFdD]?\b'
      scope: constant.numeric.float.nova
    - match: '\b\d+[lL]\b'
      scope: constant.numeric.integer.long.nova
    - match: '\b0[xX][0-9a-fA-F]+\b'
      scope: constant.numeric.hex.nova
    - match: '\b0[bB][01]+\b'
      scope: constant.numeric.binary.nova
    - match: '\b\d+\b'
      scope: constant.numeric.integer.nova

    # Keywords
    - match: '\b({{keyword}})\b'
      scope: keyword.control.nova
    - match: '\b({{type}})\b'
      scope: storage.type.nova
    - match: '\b({{contentType}})\b'
      scope: keyword.declaration.content-type.nova
    - match: '\b({{annotation}})\b'
      scope: storage.modifier.annotation.nova

    # Operators
    - match: '(\+|\-|\*|\/|\%|\+\+|\-\-|\+=|\-=|\*=|\/=|\%=|==|!=|<=|>=|<|>|&&|\|\||!|&|\||\^|~|<<|>>|>>>=|<<=|>>=|>>>=|\?|:|\?\.|\?\:|\:\:|\.\.\.|\.\.|\->|=>)'
      scope: keyword.operator.nova

    # Punctuation
    - match: '[{}()\[\];,.]'
      scope: punctuation.nova

    # Identifiers
    - match: '\b[a-zA-Z_][a-zA-Z0-9_]*\b'
      scope: variable.nova

    # Resource locations
    - match: '[a-z0-9_/.-]+:[a-z0-9_/.-]+'
      scope: constant.other.resource-location.nova

  string-escapes:
    - match: '\\.'
      scope: constant.character.escape.nova
    - match: '\\u[0-9a-fA-F]{4}'
      scope: constant.character.escape.unicode.nova
    - match: '\\U[0-9a-fA-F]{8}'
      scope: constant.character.escape.unicode.nova

repository:
  string-escapes:
    - match: '\\.'
      scope: constant.character.escape.nova
    - match: '\\u[0-9a-fA-F]{4}'
      scope: constant.character.escape.unicode.nova
    - match: '\\U[0-9a-fA-F]{8}'
      scope: constant.character.escape.unicode.nova
"#;

/// Available highlight themes
#[derive(Clone, Copy, PartialEq, Eq, Hash, Debug)]
pub enum HighlightTheme {
    Base16OceanDark,
    Base16OceanLight,
    Base16MochaDark,
    Base16MochaLight,
    Base16SolarizedDark,
    Base16SolarizedLight,
    Base16MonokaiDark,
    Base16MonokaiLight,
    Base16GruvboxDark,
    Base16GruvboxLight,
    Base16DraculaDark,
    Base16NordDark,
    InspiredGitHub,
    SolarizedDark,
    SolarizedLight,
}

impl HighlightTheme {
    pub fn name(&self) -> &'static str {
        match self {
            HighlightTheme::Base16OceanDark => "base16-ocean.dark",
            HighlightTheme::Base16OceanLight => "base16-ocean.light",
            HighlightTheme::Base16MochaDark => "base16-mocha.dark",
            HighlightTheme::Base16MochaLight => "base16-mocha.light",
            HighlightTheme::Base16SolarizedDark => "base16-solarized.dark",
            HighlightTheme::Base16SolarizedLight => "base16-solarized.light",
            HighlightTheme::Base16MonokaiDark => "base16-monokai.dark",
            HighlightTheme::Base16MonokaiLight => "base16-monokai.light",
            HighlightTheme::Base16GruvboxDark => "base16-gruvbox.dark",
            HighlightTheme::Base16GruvboxLight => "base16-gruvbox.light",
            HighlightTheme::Base16DraculaDark => "base16-dracula.dark",
            HighlightTheme::Base16NordDark => "base16-nord.dark",
            HighlightTheme::InspiredGitHub => "InspiredGitHub",
            HighlightTheme::SolarizedDark => "Solarized (dark)",
            HighlightTheme::SolarizedLight => "Solarized (light)",
        }
    }

    pub fn all() -> Vec<HighlightTheme> {
        vec![
            HighlightTheme::Base16OceanDark,
            HighlightTheme::Base16OceanLight,
            HighlightTheme::Base16MochaDark,
            HighlightTheme::Base16MochaLight,
            HighlightTheme::Base16SolarizedDark,
            HighlightTheme::Base16SolarizedLight,
            HighlightTheme::Base16MonokaiDark,
            HighlightTheme::Base16MonokaiLight,
            HighlightTheme::Base16GruvboxDark,
            HighlightTheme::Base16GruvboxLight,
            HighlightTheme::Base16DraculaDark,
            HighlightTheme::Base16NordDark,
            HighlightTheme::InspiredGitHub,
            HighlightTheme::SolarizedDark,
            HighlightTheme::SolarizedLight,
        ]
    }
}

/// Syntax highlighter for NOVA and other languages
pub struct SyntaxHighlighter {
    syntax_set: Arc<SyntaxSet>,
    theme_set: Arc<ThemeSet>,
    current_theme: HighlightTheme,
}

impl SyntaxHighlighter {
    pub fn new() -> Self {
        let mut syntax_set_builder = SyntaxSetBuilder::new();
        syntax_set_builder.add_from_folder("syntaxes", true).ok();

        // Add NOVA syntax
        let nova_syntax = SyntaxDefinition::load_from_str(NOVA_SYNTAX, true, None)
            .expect("Failed to load NOVA syntax");
        syntax_set_builder.add(nova_syntax);

        let syntax_set = syntax_set_builder.build();
        let theme_set = ThemeSet::load_defaults();

        let syntax_set_arc = Arc::new(syntax_set);
        let theme_set_arc = Arc::new(theme_set);

        Self {
            syntax_set: syntax_set_arc,
            theme_set: theme_set_arc,
            current_theme: HighlightTheme::Base16OceanDark,
        }
    }

    pub fn set_theme(&mut self, theme: HighlightTheme) {
        self.current_theme = theme;
    }

    pub fn theme(&self) -> HighlightTheme {
        self.current_theme
    }

    pub fn syntax_set(&self) -> &SyntaxSet {
        &self.syntax_set
    }

    pub fn theme_set(&self) -> &ThemeSet {
        &self.theme_set
    }

    fn nova_syntax(&self) -> &SyntaxReference {
        self.syntax_set.find_syntax_by_extension("nova")
            .expect("NOVA syntax not found")
    }

    pub fn highlight(&self, text: &str, syntax: Option<&SyntaxReference>) -> Vec<Vec<(Style, String)>> {
        let syntax = syntax.unwrap_or_else(|| self.nova_syntax());
        let theme = self.theme_set.themes.get(self.current_theme.name())
            .unwrap_or_else(|| self.theme_set.themes.values().next().unwrap());

        let mut highlighter = HighlightLines::new(syntax, theme);
        let mut result = Vec::new();

        for line in LinesWithEndings::from(text) {
            let ranges = highlighter.highlight_line(line, &self.syntax_set).unwrap_or_default();
            let mut line_result = Vec::new();
            for (style, text) in ranges {
                line_result.push((style, text.to_string()));
            }
            result.push(line_result);
        }

        result
    }

    pub fn highlight_to_html(&self, text: &str, syntax: Option<&SyntaxReference>) -> String {
        let syntax = syntax.unwrap_or_else(|| self.nova_syntax());
        let theme = self.theme_set.themes.get(self.current_theme.name())
            .unwrap_or_else(|| self.theme_set.themes.values().next().unwrap());

        let mut highlighter = HighlightLines::new(syntax, theme);
        let mut html = String::new();

        html.push_str("<pre><code>");

        for line in LinesWithEndings::from(text) {
            let ranges = highlighter.highlight_line(line, &self.syntax_set).unwrap_or_default();

            for (style, text) in ranges {
                let color = format!("#{:02x}{:02x}{:02x}", style.foreground.r, style.foreground.g, style.foreground.b);
                let bg_color = if style.background.r != 0 || style.background.g != 0 || style.background.b != 0 {
                    format!("background-color: #{:02x}{:02x}{:02x};", style.background.r, style.background.g, style.background.b)
                } else {
                    String::new()
                };

                let mut style_str = format!("color: {};", color);
                if !bg_color.is_empty() {
                    style_str.push_str(&bg_color);
                }
                if style.font_style.contains(syntect::highlighting::FontStyle::BOLD) {
                    style_str.push_str("font-weight: bold;");
                }
                if style.font_style.contains(syntect::highlighting::FontStyle::ITALIC) {
                    style_str.push_str("font-style: italic;");
                }
                if style.font_style.contains(syntect::highlighting::FontStyle::UNDERLINE) {
                    style_str.push_str("text-decoration: underline;");
                }

                let escaped = html_escape(text);
                html.push_str(&format!("<span style=\"{}\">{}</span>", style_str, escaped));
            }
        }

        html.push_str("</code></pre>");
        html
    }

    pub fn syntax_for_path(&self, path: &std::path::Path) -> Option<&SyntaxReference> {
        if let Some(ext) = path.extension().and_then(|e| e.to_str()) {
            self.syntax_set.find_syntax_by_extension(ext)
        } else {
            None
        }
    }

    pub fn syntax_for_name(&self, name: &str) -> Option<&SyntaxReference> {
        self.syntax_set.find_syntax_by_name(name)
    }
}

impl Default for SyntaxHighlighter {
    fn default() -> Self {
        Self::new()
    }
}

fn html_escape(text: &str) -> String {
    text.replace('&', "&")
        .replace('<', "<")
        .replace('>', ">")
        .replace('"', r#"""#)
        .replace('\'', r#"'"#)
}

/// Thread-safe syntax highlighter
pub struct SharedSyntaxHighlighter {
    inner: Arc<RwLock<SyntaxHighlighter>>,
}

impl SharedSyntaxHighlighter {
    pub fn new() -> Self {
        Self {
            inner: Arc::new(RwLock::new(SyntaxHighlighter::new())),
        }
    }

    pub fn set_theme(&self, theme: HighlightTheme) {
        self.inner.write().set_theme(theme);
    }

    pub fn theme(&self) -> HighlightTheme {
        self.inner.read().theme()
    }

    pub fn highlight(&self, text: &str, syntax: Option<&SyntaxReference>) -> Vec<Vec<(Style, String)>> {
        self.inner.read().highlight(text, syntax)
    }

    pub fn highlight_to_html(&self, text: &str, syntax: Option<&SyntaxReference>) -> String {
        self.inner.read().highlight_to_html(text, syntax)
    }

    pub fn syntax_for_path(&self, path: &std::path::Path) -> Option<Arc<SyntaxReference>> {
        self.inner.read().syntax_for_path(path).map(|s| Arc::new(s.clone()))
    }

    pub fn syntax_for_name(&self, name: &str) -> Option<Arc<SyntaxReference>> {
        self.inner.read().syntax_for_name(name).map(|s| Arc::new(s.clone()))
    }

    pub fn syntax_set(&self) -> Arc<SyntaxSet> {
        Arc::clone(&self.inner.read().syntax_set)
    }

    pub fn theme_set(&self) -> Arc<ThemeSet> {
        Arc::clone(&self.inner.read().theme_set)
    }

    pub fn nova_syntax(&self) -> Arc<SyntaxReference> {
        let guard = self.inner.read();
        let syntax_ref = guard.nova_syntax();
        Arc::new(syntax_ref.clone())
    }
}

impl Default for SharedSyntaxHighlighter {
    fn default() -> Self {
        Self::new()
    }
}

impl Clone for SharedSyntaxHighlighter {
    fn clone(&self) -> Self {
        Self {
            inner: Arc::clone(&self.inner),
        }
    }
}