"""Source boundary and regression checks. Run from repository root."""
import re
import sys
import subprocess
from pathlib import Path
from xml.etree import ElementTree

EDITOR = Path('feature/theme/src/commonMain/kotlin/com/trackr/ui/screens/me')
REMOVED = re.compile(
    r'\b(?:ComponentSlot|TrackrComponentKit|SlotRenderer|ThemeComponents|'
    r'isDashboard|PageStyle|pageStyle|CardLayoutStyle|cardLayoutOverride|adaptiveTileItems)\b|'
    r'TrackrTheme\s*\.\s*kit\b'
)
IDENTITY = re.compile(
    r'\b(?:baseStyle|VisualStyle|ThemePackRegistry|\w+ThemePack|supportsDynamicColor|'
    r'defaultHeroStyle|paletteOverride|appearanceOverride)\b|TrackrTheme\s*\.\s*resolved\b'
)
INFER = re.compile(r'(?:colorScheme\.\w+|cardCornerRadius|inverseAccent|\.heroStyle)\s*(?:==|!=|>=|<=|>|<)')
CONTRACTS = {
    'StopDetailScreenTest': {'dashboard_promotesNearestLineAndKeepsBoardingActions'},
    'LineDetailThemeParityTest': {
        'arrivalStates_matchAcrossPresetsAndMixedLinePanelOverrides',
        'busFollowPanel_actionsAndTrackStatesMatchAcrossPresetsAndMixedOverrides',
        'busListAndChromeActions_matchAcrossPresetsAndMixedOverrides',
        'topBarAndLinePanelMix_keepsSingleTimetableEntryAndLineMetadata',
        'emptyAndNonEmptyBusList_matchActionCapabilityAcrossLinePanels',
        'independentThreeSlotMix_keepsAllActionsOnceWithIdenticalEvents',
        'topBarAndLinePanelMix_keepsExactlyOneDirectionIndicator',
        'clearingBusesDuringExitAnimation_disablesBusListImmediatelyAndMatchesReducedMotion',
        'lineInfoRemainsVisible_acrossDarkLightAndLargeFontScale',
    },
    'ThemeSwitchNavigationTest': {'switchingThemeAndTabBarStyle_withNavDisplay_preservesMultiTabStacksScrollAndInput'},
    'RouteComponentTest': {'editorAndFooter_alwaysOfferEachActionOnce'},
    'PersistentPreferencesTest': {'settingsSurviveReopeningAndClampInvalidValues'},
    'BusHomeScreenTest': {
        'mixedHeaderAndActions_keepExactlyOneEntryForEachEnabledAction',
        'mixedCollections_renderRealTemplatesAcrossPresets',
        'dashboard_mixedFavoritesAndSingleNearby_matchTheArtboard',
    },
    'TrackrThemeTest': {'actualPaletteChanges_withoutChangingKitOrTypography'},
    'ThemeResolverTest': {'paletteAndAppearanceOverrides_preserveComponentStyleAndMotion'},
    'UxProfileCodecTest': {'legacyComponentsAndColumnsAreIgnoredWhileCoarseOverridesRoundTrip'},
    'ThemeSettingsScreenTest': {
        'switchingPreset_keepsOneEditorAndCoarseOverrides',
        'picker_appliesCoarseOverridesAndPalette',
    },
}


def violations(path, text):
    code = re.sub(r'/\*.*?\*/|//[^\n]*', '', text, flags=re.S).replace('`', '')
    if REMOVED.search(code):
        yield 'removed slot/page selector or legacy column switch'
    if str(path).startswith('core/designsystem/'):
        return
    editor = path.parent == EDITOR and path.stem in {'ThemeSettingsViewModel', 'ThemeSettingsScreen', 'DashboardPreview'}
    if not editor and IDENTITY.search(code):
        yield 'preset identity outside theme editor'
    if INFER.search(code) and not editor:
        yield 'visual value used to infer layout'
    if (
        re.search(r'\b(?:ViewModel|\w+ViewModel)\b', path.stem)
        and not editor
        and re.search(r'\b(?:TrackrTheme|UxProfile)\b', code)
        and path.stem != 'AppShellViewModel'
    ):
        yield 'business VM reads theme choices'


def self_test():
    p = Path('feature/new/src/commonMain/NewScreen.kt')
    for bad in (
        'val s = ComponentSlot.Favorites',
        'val k = TrackrTheme.kit',
        'import a.isDashboard as special',
        'val special = theme.baseStyle',
        'fun compact() = TrackrTheme.resolved.iconPack',
        'val ux = palette.supportsDynamicColor',
        'when (x.pageStyle) {}',
        'if (theme.cardCornerRadius >= 26.dp) foo()',
        'adaptiveTileItems(rows)',
        'val a = profile.appearanceOverride',
    ):
        if not list(violations(p, bad)):
            raise SystemExit('missed forbidden sample: ' + bad)
    for good in (
        'if (width < 320.dp) spanAll()',
        'val ink = MaterialTheme.colorScheme.primary',
        'if (TrackrTheme.motion.reducedMotion) snap()',
        'val bento = TrackrTheme.componentStyle == ComponentStyle.Bento',
        'TrackrTopBar(title = "Hi")',
        'TrackrActionBar(buttons = emptyList())',
    ):
        if list(violations(p, good)):
            raise SystemExit('rejected legitimate sample: ' + good)


def assertions(source, method):
    match = re.search(r'(?m)^    fun\s+' + method + r'\s*\(', source)
    if not match:
        return []
    body = re.split(r'(?m)^    }\s*$', source[match.end():], maxsplit=1)[0]
    return re.findall(r'\bassert\w*\s*\(', re.sub(r'//[^\n]*', '', body))


def main():
    self_test()
    failures = []
    modules = [*Path('feature').glob('*'), *Path('core').glob('*'), Path('composeApp'), Path('androidApp')]
    suites = {}
    for module in modules:
        for path in (module / 'src').glob('*/**/*.kt'):
            source = path.relative_to(module / 'src').parts[0]
            if source.endswith('Test') and path.stem in CONTRACTS:
                suites.setdefault(path.stem, []).append((module, path))
            if module.parent == Path('core') and module.name not in ('ui', 'designsystem'):
                continue
            if source == 'main' or source.endswith('Main'):
                failures.extend(f'{path}: {issue}' for issue in violations(path, path.read_text()))
    for suite, methods in CONTRACTS.items():
        paths = suites.get(suite, [])
        if len(paths) != 1:
            failures.append('missing or duplicate suite ' + suite)
            continue
        module, path = paths[0]
        tests = path.read_text()
        old_tests = ''
        if '--base' in sys.argv:
            sha = sys.argv[sys.argv.index('--base') + 1]
            old_tests = subprocess.check_output(['git', 'show', f'{sha}:{path.as_posix()}'], text=True)
        for name in methods:
            checks = assertions(tests, name)
            if not checks:
                failures.append('missing contract or assertions: ' + name)
            if old_tests and len(checks) < len(assertions(old_tests, name)):
                failures.append('lost protected assertions: ' + name)
        if '--results' in sys.argv:
            passed = set()
            for report in (module / 'build/test-results/testAndroidHostTest').glob('TEST-*.' + suite + '.xml'):
                for case in ElementTree.parse(report).iter('testcase'):
                    if not len(case):
                        passed.add(case.get('name').split('[')[0])
            failures.extend('not executed: ' + name for name in methods - passed)
    if failures:
        raise SystemExit('\n'.join(failures))
    print('Theme boundaries and contracts verified')


if __name__ == '__main__':
    main()
