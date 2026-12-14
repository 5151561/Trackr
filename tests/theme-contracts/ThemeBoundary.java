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
    static final Pattern page = Pattern.compile("^(?:Scaffold|NavDisplay|.*Screen|.*NavHost)$");

    static List<String> check(KtFile file, String path) {
        var errors = new ArrayList<String>();
        boolean editor = path.matches("feature/me/src/commonMain/kotlin/com/trackr/ui/screens/me/(ThemeSettingsScreen|ThemeSettingsViewModel|DashboardPreview|ComponentPicker)\\.kt");
        var aliases = new HashMap<String, String>();
        for (var directive : file.getImportDirectives()) {
            if (directive.getAliasName() != null && directive.getImportedFqName() != null)
                aliases.put(directive.getAliasName(), directive.getImportedFqName().shortName().asString());
        }
        var names = new ArrayList<KtSimpleNameExpression>();
        var conditions = new ArrayList<KtExpression>();
        var assignments = new HashMap<String, String>();
        file.accept(new KtTreeVisitorVoid() {
            @Override public void visitSimpleNameExpression(KtSimpleNameExpression expression) {
                names.add(expression);
                super.visitSimpleNameExpression(expression);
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
        return errors;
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
                "fun f() = when (TrackrTheme.specs.surface.cardCornerRadius) { else -> A() }"
            )) if (check(psi.createFile("Fixture.kt", sample), "Fixture.kt").isEmpty())
                throw new IllegalStateException("Expected violation: " + sample);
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
