import java.io.File
import org.jetbrains.kotlin.cli.jvm.compiler.EnvironmentConfigFiles
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment
import org.jetbrains.kotlin.com.intellij.openapi.util.Disposer
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.psi.*

private val visualNames = setOf(
    "colorScheme", "cardCornerRadius", "inverseAccent", "presetName", "heroStyle", "useNativeMaterialSwitch",
)
private val pageName = Regex("Scaffold|NavDisplay|.*Screen|.*NavHost")

// 仅追踪当前作用域可见的声明，避免把其他函数里的同名变量当成主题别名。
private fun KtNameReferenceExpression.binding(): KtExpression? {
    val name = getReferencedName()
    for (scope in generateSequence(parent) { it.parent }) {
        if (scope is KtFunction && scope.valueParameters.any { it.name == name }) return null
        if (scope !is KtBlockExpression && scope !is KtFile && scope !is KtClassBody) continue
        for (child in scope.children) {
            if (scope is KtBlockExpression && child.textRange.endOffset > textOffset) break
            if (child !is KtNamedDeclaration || child.name != name) continue
            when (child) {
                is KtProperty -> return child.initializer ?: child.getter?.bodyExpression
                is KtNamedFunction -> if (!child.hasBlockBody()) return child.bodyExpression
            }
        }
    }
    return null
}

private class ThemeBoundary(file: KtFile) : KtTreeVisitorVoid() {
    val errors = mutableListOf<String>()
    private val imports = file.importDirectives.mapNotNull { directive ->
        val alias = directive.aliasName ?: return@mapNotNull null
        directive.importedFqName?.let { alias to it.shortName().asString() }
    }.toMap()

    private fun KtSimpleNameExpression.originalName() = imports[getReferencedName()] ?: getReferencedName()

    private inner class Sources : KtTreeVisitorVoid() {
        private val seen = mutableSetOf<KtExpression>()
        var fromVisual = false
        var fromStyle = false

        override fun visitSimpleNameExpression(expression: KtSimpleNameExpression) {
            val name = expression.originalName()
            if (name in visualNames) fromVisual = true
            if (name == "componentStyle" || name == "ComponentStyle") fromStyle = true
            if (expression !is KtNameReferenceExpression) return
            if ((expression.parent as? KtQualifiedExpression)?.selectorExpression === expression) return
            expression.binding()?.takeIf(seen::add)?.accept(this)
        }
    }

    private fun inspect(branch: KtExpression, conditions: List<KtExpression>) {
        val sources = Sources()
        conditions.forEach { it.accept(sources) }
        if (sources.fromVisual) errors += "visual value controls branch: ${conditions.first().text}"
        if (!sources.fromStyle) return
        branch.accept(object : KtTreeVisitorVoid() {
            override fun visitCallExpression(expression: KtCallExpression) {
                val name = (expression.calleeExpression as? KtSimpleNameExpression)?.originalName()
                if (name != null && pageName.matches(name)) errors += "component style selects page: $name"
                super.visitCallExpression(expression)
            }
        })
    }

    override fun visitIfExpression(expression: KtIfExpression) {
        expression.condition?.let { inspect(expression, listOf(it)) }
        super.visitIfExpression(expression)
    }

    override fun visitWhenExpression(expression: KtWhenExpression) {
        val conditions = buildList {
            expression.subjectExpression?.let(::add)
            for (entry in expression.entries) {
                for (condition in entry.conditions) {
                    if (condition is KtWhenConditionWithExpression) condition.expression?.let(::add)
                }
            }
        }
        inspect(expression, conditions)
        super.visitWhenExpression(expression)
    }
}

private fun KtFile.violations(): List<String> {
    val visitor = ThemeBoundary(this)
    accept(visitor)
    return visitor.errors
}

private fun selfTest(psi: KtPsiFactory) {
    listOf(
        "val ink = MaterialTheme.colorScheme.primary\nfun f() = if (ink == Color.Black) first() else second()",
        "val a get() = MaterialTheme.colorScheme.primary\nval b = a\nfun f() = when (b) { else -> A() }",
        "fun f() = if (TrackrTheme.componentStyle == ComponentStyle.Bento) OtherScreen() else NormalScreen()",
        "import a.HomeScreen as Home\nfun style() = TrackrTheme.componentStyle\nfun f() = when (style()) { else -> Home() }",
        "fun f() { val s = TrackrTheme.componentStyle; val b = s == ComponentStyle.Bento; when { b -> Scaffold() } }"
    ).forEach { sample ->
        check(psi.createFile("Fixture.kt", sample).violations().isNotEmpty()) { "Unexpected result for bad sample: $sample" }
    }
    listOf(
        "fun f() = if (TrackrTheme.componentStyle == ComponentStyle.Bento) Tile() else Card()",
        "fun f() = when (TrackrTheme.componentStyle) { else -> TrackrTopBar() }",
        "fun f() = if (loggedIn) HomeScreen() else LoginScreen()",
        "fun a() { val ink = MaterialTheme.colorScheme.primary }\nfun b(ink: Boolean) { if (ink) A() }",
        "fun f() = if (name == \"colorScheme\") A() else B()"
    ).forEach { sample ->
        check(psi.createFile("Fixture.kt", sample).violations().isEmpty()) { "Unexpected result for good sample: $sample" }
    }
}

@OptIn(org.jetbrains.kotlin.K1Deprecation::class, CompilerConfiguration.Internals::class)
fun main() {
    val disposable = Disposer.newDisposable()
    try {
        val environment = KotlinCoreEnvironment.createForProduction(
            disposable, CompilerConfiguration(), EnvironmentConfigFiles.JVM_CONFIG_FILES,
        )
        val psi = KtPsiFactory(environment.project, false)
        selfTest(psi)
        val sourcePath = Regex(""".*/src/(main|[^/]*Main)/.*\.kt""")
        val failures = mutableListOf<String>()
        var scanned = 0
        for (root in listOf("feature", "core/ui", "composeApp", "androidApp")) {
            val before = scanned
            val files = File(root).walkTopDown().onEnter { it.name != "build" }
                .filter { it.isFile && sourcePath.matches(it.invariantSeparatorsPath) }
            for (file in files) {
                scanned++
                val source = psi.createFile(file.name, file.readText())
                source.violations().mapTo(failures) { "$file: $it" }
            }
            check(scanned > before) { "No Kotlin sources found under $root" }
        }
        check(failures.isEmpty()) { failures.joinToString("\n") }
        println("Theme boundary checked in $scanned Kotlin files")
    } finally {
        Disposer.dispose(disposable)
    }
}
