"""Source boundary and regression checks. Run from repository root."""
import re
import sys
import subprocess
from pathlib import Path
from xml.etree import ElementTree

EDITOR = Path('feature/theme/src/commonMain/kotlin/com/trackr/ui/screens/me')
GLOBAL = re.compile(r'\b(?:isDashboard|isBento|PageStyle|pageStyle|CardLayoutStyle|cardLayoutOverride|adaptiveTileItems)\b')
IDENTITY = re.compile(r'\b(?:baseStyle|VisualStyle|ThemePackRegistry|\w+ThemePack|supportsDynamicColor|defaultHeroStyle|paletteOverride)\b|TrackrTheme\s*\.\s*resolved\b')
INFER = re.compile(r'(?:colorScheme\.\w+|cardCornerRadius|inverseAccent|\.heroStyle)\s*(?:==|!=|>=|<=|>|<)')
GENERIC_CHROME_RENDER = re.compile(r'\.\s*(?:topBar|actionBar|settingsRows)\s*\??\.\s*(?:Render|appendItems)\s*\(')
GENERIC_CHROME_ALIAS = re.compile(r'\b(?:val|var)\s+(\w+)(?:\s*:\s*[^=\n]+)?\s*(?:=|get\(\)\s*=)\s*[^\n;]*\.\s*(?:topBar|actionBar|settingsRows)\b')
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
    'BusHomeScreenTest': {'mixedHeaderAndActions_keepExactlyOneEntryForEachEnabledAction', 'mixedCollections_renderRealTemplatesAcrossPresets', 'dashboard_mixedFavoritesAndSingleNearby_matchTheArtboard'},
    'TrackrThemeTest': {'actualPaletteChanges_withoutChangingKitOrTypography'},
    'ThemeResolverTest': {'thirdPreset_canUseMixedDefaultsWithoutAnyPageSelector', 'singleComponentOverride_isLocal', 'paletteOverride_preservesAllComponents'},
    'UxProfileCodecTest': {'componentChoices_roundTripAndIgnoreLegacyColumns'},
    'ThemeSettingsScreenTest': {
        'picker_appliesIndependentComponentsAndPalette',
        'componentEditor_preservesPaletteAndMotionAndMixesItsOwnControls',
        'switchingPreset_keepsOneEditorAndAllComponentChoices',
    },
}

def violations(path, text):
    # Reject sources even when renamed at the import, assigned to an alias or passed through a VM.
    code = re.sub(r'/\*.*?\*/|//[^\n]*', '', text, flags=re.S).replace('`', '')
    if GLOBAL.search(code):
        yield 'global page selector or legacy column switch'
    if str(path).startswith('core/designsystem/'):
        return
    editor = path.parent == EDITOR and path.stem in {'ThemeSettingsViewModel', 'ThemeSettingsScreen', 'DashboardPreview'}
    if not editor and IDENTITY.search(code):
        yield 'preset identity outside theme editor'
    if INFER.search(code) and not editor:
        yield 'visual value used to infer layout'
    if re.search(r'\b(?:ViewModel|\w+ViewModel)\b', path.stem) and not editor and re.search(r'\b(?:TrackrTheme|ComponentSlot|UxProfile)\b', code) and path.stem != 'AppShellViewModel':
        yield 'business VM reads component choices'
    if re.search(r'\b(?:dashboard|useDashboard)\s*(?::\s*Boolean|=\s*isDashboard)', code):
        yield 'page flag passed through component API'
    if GENERIC_CHROME_RENDER.search(code):
        yield 'generic chrome slot calls Render/appendItems'
    for alias in GENERIC_CHROME_ALIAS.findall(code):
        if re.search(rf'\b{re.escape(alias)}\s*\??\.\s*(?:Render|appendItems)\s*\(', code):
            yield 'generic chrome alias calls Render/appendItems'

def self_test():
    p = Path('feature/new/src/commonMain/NewScreen.kt')
    for bad in ('import a.isDashboard as special', 'val special = theme.baseStyle',
                'fun compact() = TrackrTheme.resolved.iconPack', 'val ux = palette.supportsDynamicColor',
                'when (x.pageStyle) {}', 'if (theme.cardCornerRadius >= 26.dp) foo()',
                'adaptiveTileItems(rows)', 'fun Item(dashboard: Boolean)',
                'TrackrTheme.kit.topBar.Render(classic = {}, bento = {})',
                'TrackrTheme.kit.actionBar.Render(classic = {}, bento = {})',
                'TrackrTheme.kit.settingsRows.Render(classic = {}, bento = {})',
                'TrackrTheme.kit.settingsRows.appendItems(classic = {}, bento = {})',
                'TrackrTheme.kit.settingsRows?.Render(classic = {}, bento = {})',
                'val rows = TrackrTheme.kit.settingsRows\nrows.Render(classic = {}, bento = {})',
                'val bar get() = TrackrTheme.kit.topBar\nbar.appendItems(classic = {}, bento = {})'):
        if not list(violations(p, bad)):
            raise SystemExit('missed forbidden sample: ' + bad)
    for good in ('if (width < 320.dp) spanAll()', 'val ink = MaterialTheme.colorScheme.primary',
                 'if (TrackrTheme.motion.reducedMotion) snap()',
                 'val d = TrackrTheme.kit.settingsRows.dense',
                 'TrackrTopBar(title = "Hi")',
                 'TrackrActionBar(buttons = emptyList())'):
        if list(violations(p, good)):
            raise SystemExit('rejected legitimate sample: ' + good)

def assertions(source, method):
    # Backstop for deleting assertions while keeping the contract's test name.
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
