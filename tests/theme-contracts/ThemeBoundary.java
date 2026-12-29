import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;
import org.jetbrains.kotlin.cli.jvm.compiler.*;
import org.jetbrains.kotlin.com.intellij.openapi.util.Disposer;
import org.jetbrains.kotlin.config.CompilerConfiguration;
import org.jetbrains.kotlin.psi.*;

/** Parse Kotlin with the compiler bundled in the pinned Gradle distribution. */
class ThemeBoundary {
    // Never use the settings editor's selection model as a business rendering input.
    static final Set<String> identity = Set.of(
        "baseStyle", "appearanceOverride", "paletteOverride", "componentDefaults", "VisualStyle", "ComponentSlot",
        "ComponentStyle", "ThemePackRegistry", "ThemePack", "supportsDynamicColor", "defaultHeroStyle",
        "MaterialThemePack", "NothingThemePack", "PageStyle", "pageStyle", "isDashboard"
    );
    static final Set<String> editorFunctions = Set.of(
        "ThemeSettingsScreen", "DashboardPreview", "ComponentPicker", "ThemeSettingsViewModel",
        "ThemeSettingsEvent", "onEvent", "SetAppearance", "SetPalette", "SetComponent", "SetVisualStyle"
    );
    static final Pattern visual = Pattern.compile(
        "\\b(colorScheme|cardCornerRadius|inverseAccent|presetName|heroStyle|useNativeMaterialSwitch)\\b"
    );
    static final Set<String> genericChrome = Set.of("topBar", "actionBar", "settingsRows");
    static final Set<String> pureModelSlots = Set.of("linePanel");
    static final Pattern eventInRender = Pattern.compile("\\b(?:[A-Z]\\w*Event|onEvent)\\b");
    static final Set<String> renderMethods = Set.of("Render", "appendItems");
    static final Pattern page = Pattern.compile("^(?:Scaffold|NavDisplay|.*Screen|.*NavHost)$");

    static List<String> check(KtFile file, String path) {
        var errors = new ArrayList<String>();
        boolean editor = path.matches("feature/theme/src/commonMain/kotlin/com/trackr/ui/screens/me/(ThemeSettingsScreen|ThemeSettingsViewModel|DashboardPreview|ComponentPicker)\\.kt");
        var aliases = new HashMap<String, String>();
        for (var directive : file.getImportDirectives()) {
            if (directive.getAliasName() != null && directive.getImportedFqName() != null)
                aliases.put(directive.getAliasName(), directive.getImportedFqName().shortName().asString());
        }
        var names = new ArrayList<KtSimpleNameExpression>();
        var conditions = new ArrayList<KtExpression>();
        var assignments = new HashMap<String, String>();
        var qualifiedCalls = new ArrayList<KtQualifiedExpression>();
        file.accept(new KtTreeVisitorVoid() {
            @Override public void visitSimpleNameExpression(KtSimpleNameExpression expression) {
                names.add(expression);
                super.visitSimpleNameExpression(expression);
            }
            @Override public void visitDotQualifiedExpression(KtDotQualifiedExpression expression) {
                qualifiedCalls.add(expression);
                super.visitDotQualifiedExpression(expression);
            }
            @Override public void visitSafeQualifiedExpression(KtSafeQualifiedExpression expression) {
                qualifiedCalls.add(expression);
                super.visitSafeQualifiedExpression(expression);
            }
            @Override public void visitProperty(KtProperty p) {
                var expr = p.getInitializer();
                if (expr == null && p.getGetter() != null) expr = p.getGetter().getBodyExpression();
                if (expr != null && p.getName() != null) assignments.put(p.getName(), expr.getText());
                super.visitProperty(p);
            }
            @Override public void visitNamedFunction(KtNamedFunction f) {
                if (f.getName() != null && !f.hasBlockBody() && f.getBodyExpression() != null)
                    assignments.put(f.getName(), f.getBodyExpression().getText());
                super.visitNamedFunction(f);
            }
            @Override public void visitIfExpression(KtIfExpression expr) {
                if (expr.getCondition() != null) conditions.add(expr.getCondition());
                super.visitIfExpression(expr);
            }
            @Override public void visitWhenExpression(KtWhenExpression expr) {
                if (expr.getSubjectExpression() != null) conditions.add(expr.getSubjectExpression());
                for (var entry : expr.getEntries()) for (var condition : entry.getConditions())
                    if (condition instanceof KtWhenConditionWithExpression c && c.getExpression() != null)
                        conditions.add(c.getExpression());
                super.visitWhenExpression(expr);
            }
        });
        for (var name : names) {
            var symbol = aliases.getOrDefault(name.getReferencedName(), name.getReferencedName());
            boolean forbidden = identity.contains(symbol);
            boolean wholePage = page.matcher(symbol).matches();
            if (!forbidden && !wholePage) continue;
            boolean allowed = false;
            for (var node = name.getParent(); node != null; node = node.getParent()) {
                if (editor && (node instanceof KtImportDirective ||
                    node instanceof KtNamedDeclaration d && d.getName() != null && editorFunctions.contains(d.getName())))
                    allowed = true;
                if (wholePage && node instanceof KtCallExpression call && call.getCalleeExpression() != null &&
                    Set.of("Render", "appendItems").contains(call.getCalleeExpression().getText()))
                    errors.add("component selects page " + symbol);
            }
            if (forbidden && !allowed) errors.add("forbidden theme selector " + symbol);
        }
        // Conservative file-local propagation through value aliases and expression getters.
        var tainted = new HashSet<String>();
        boolean changed;
        do {
            changed = false;
            for (var binding : assignments.entrySet()) {
                String value = binding.getValue().replaceAll("\"[^\"]*\"", "");
                if (visual.matcher(value).find() || references(value, tainted))
                    changed |= tainted.add(binding.getKey());
            }
        } while (changed);
        for (var condition : conditions) {
            var text = condition.getText();
            if (visual.matcher(text).find() || references(text, tainted))
                errors.add("visual value controls branch: " + text);
        }
        // Generic chrome slots must use single-API designsystem components, never Render/appendItems.
        var chromeAliases = new HashSet<String>();
        boolean chromeChanged;
        do {
            chromeChanged = false;
            for (var binding : assignments.entrySet()) {
                String tail = trailingIdentifier(binding.getValue());
                if (genericChrome.contains(tail) || chromeAliases.contains(tail))
                    chromeChanged |= chromeAliases.add(binding.getKey());
            }
        } while (chromeChanged);
        var pureModelAliases = new HashSet<String>();
        boolean pureModelChanged;
        do {
            pureModelChanged = false;
            for (var binding : assignments.entrySet()) {
                String tail = trailingIdentifier(binding.getValue());
                if (pureModelSlots.contains(tail) || pureModelAliases.contains(tail))
                    pureModelChanged |= pureModelAliases.add(binding.getKey());
            }
        } while (pureModelChanged);
        for (var expr : qualifiedCalls) {
            var selector = expr.getSelectorExpression();
            if (!(selector instanceof KtCallExpression call) || call.getCalleeExpression() == null) continue;
            var callee = call.getCalleeExpression().getText();
            if (!renderMethods.contains(callee)) continue;
            var receiverTail = trailingIdentifier(expr.getReceiverExpression().getText());
            if (genericChrome.contains(receiverTail) || chromeAliases.contains(receiverTail)) {
                errors.add("generic chrome slot must not call " + callee + ": " + expr.getText());
            }
            if (pureModelSlots.contains(receiverTail) || pureModelAliases.contains(receiverTail)) {
                var argsText = call.getText().replaceAll("/\\*[\\s\\S]*?\\*/|//[^\\n]*", "");
                if (eventInRender.matcher(argsText).find()) {
                    errors.add("pure-model slot " + receiverTail + "." + callee + " must not bind Event/onEvent inside style branches");
                }
            }
        }
        return errors;
    }

    static String trailingIdentifier(String expr) {
        String trimmed = expr.trim();
        var matcher = Pattern.compile("([a-zA-Z_][a-zA-Z0-9_]*)\\s*$").matcher(trimmed);
        return matcher.find() ? matcher.group(1) : "";
    }

    static boolean references(String text, Set<String> tokens) {
        if (tokens.isEmpty()) return false;
        for (var token : text.split("[^a-zA-Z0-9_]+")) if (tokens.contains(token)) return true;
        return false;
    }

    public static void main(String[] args) throws Exception {
        var disposable = Disposer.newDisposable();
        try {
            var environment = KotlinCoreEnvironment.createForProduction(
                disposable, new CompilerConfiguration(), EnvironmentConfigFiles.JVM_CONFIG_FILES);
            var psi = new KtPsiFactory(environment.getProject(), false);
            for (var sample : List.of(
                "import a.VisualStyle as V\nfun choose(x: V) = x",
                "val a get() = MaterialTheme.colorScheme.primary\nval b = a\nfun f() = if (b == red) A() else B()",
                "fun f() = kit.hero.Render(classic = { A() }, bento = { HomeScreen() })",
                "fun f() = when (TrackrTheme.specs.surface.cardCornerRadius) { else -> A() }",
                "fun f() = TrackrTheme.kit.topBar.Render(classic = { A() }, bento = { B() })",
                "fun f() = TrackrTheme.kit.actionBar.Render(classic = { A() }, bento = { B() })",
                "fun f() = TrackrTheme.kit.settingsRows.Render(classic = { A() }, bento = { B() })",
                "fun f() = TrackrTheme.kit.settingsRows.appendItems(classic = { A() }, bento = { B() })",
                "fun f() = TrackrTheme.kit.settingsRows?.Render(classic = { A() }, bento = { B() })",
                "val rows = TrackrTheme.kit.settingsRows\nfun f() = rows.Render(classic = { A() }, bento = { B() })",
                "val bar get() = TrackrTheme.kit.topBar\nfun f() = bar.appendItems(classic = {}, bento = {})",
                "val panel = TrackrTheme.kit.linePanel\nfun f() = panel.Render(classic = { Hero(onEvent = onEvent) }, bento = { Dash() })",
                "fun f() = TrackrTheme.kit.linePanel.Render(classic = { A() }, bento = { send(LineDetailEvent.Back) })"
            )) if (check(psi.createFile("Fixture.kt", sample), "Fixture.kt").isEmpty())
                throw new IllegalStateException("Expected violation: " + sample);
            for (var good : List.of(
                "val d = TrackrTheme.kit.settingsRows.dense",
                "val fixed = TrackrTheme.kit.topBar.fixed",
                "fun f() = TrackrTopBar(title = \"x\")",
                "fun f() = TrackrTheme.kit.hero.Render(classic = { A() }, bento = { B() })",
                "val panel = TrackrTheme.kit.linePanel\nfun f() = panel.Render(classic = { Hero(model) }, bento = { Dash(model) })"
            )) if (!check(psi.createFile("Good.kt", good), "Good.kt").isEmpty())
                throw new IllegalStateException("Rejected legitimate sample: " + good);
            var failures = new ArrayList<String>();
            for (var root : List.of("feature", "core/ui", "composeApp", "androidApp")) {
                try (var files = Files.walk(Path.of(root))) {
                    for (var file : files.filter(p -> p.toString().replace('\\','/').matches(
                        ".*/src/(main|[^/]*Main)/.*\\.kt")).toList()) {
                        var path = file.toString().replace('\\','/');
                        var source = Files.readString(file);

                        for (var error : check(psi.createFile(file.getFileName().toString(), source), path))
                            failures.add(path + ": " + error);
                    }
                }
            }
            if (!failures.isEmpty()) throw new IllegalStateException(String.join("\n", failures));
        } finally {
            Disposer.dispose(disposable);
        }
    }
}
