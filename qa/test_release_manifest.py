"""Check release APK manifest XML decoded by 'apkanalyzer manifest print'."""
import argparse
import sys
import xml.etree.ElementTree as ET


ANDROID = '{http://schemas.android.com/apk/res/android}'
HOME = 'com.minimalist.launcher.ui.launcher.LauncherActivity'
FILE_PROVIDER = 'androidx.core.content.FileProvider'
COMPONENTS = {'activity', 'activity-alias', 'receiver', 'service', 'provider'}
PRIVILEGED_EXPORTS = {
    ('service', 'androidx.work.impl.background.systemjob.SystemJobService'):
        'android.permission.BIND_JOB_SERVICE',
    ('receiver', 'androidx.work.impl.diagnostics.DiagnosticsReceiver'): 'android.permission.DUMP',
    ('receiver', 'androidx.profileinstaller.ProfileInstallReceiver'): 'android.permission.DUMP',
}


def is_home_filter(intent_filter):
    actions = {e.get(ANDROID + 'name') for e in intent_filter.findall('action')}
    categories = {e.get(ANDROID + 'name') for e in intent_filter.findall('category')}
    return ('android.intent.action.MAIN' in actions and
            {'android.intent.category.HOME', 'android.intent.category.DEFAULT'} <= categories)


def check_manifest(root, paths_id=None):
    app = root.find('application')
    package = root.get('package')
    if root.tag != 'manifest' or app is None or not package:
        raise ValueError('Expected a merged APK manifest with a package and application')
    if app.get(ANDROID + 'debuggable', 'false') != 'false':
        raise ValueError('Expected a non-debuggable release APK')

    forbidden = {'android.permission.INTERNET', 'android.permission.QUERY_ALL_PACKAGES'}
    for element in root:
        if element.tag in {'uses-permission', 'uses-permission-sdk-23', 'uses-permission-sdk-m'}:
            permission = element.get(ANDROID + 'name')
            if permission in forbidden:
                raise ValueError(f'Release requests {permission}')

    home_found = False
    recap_providers = []
    for component in app:
        if component.tag not in COMPONENTS:
            continue
        name = component.get(ANDROID + 'name', '')
        if name.startswith('.') or '.' not in name:
            name = package + '.' + name.lstrip('.')
        if component.tag == 'provider' and name == FILE_PROVIDER:
            recap_providers.append(component)

        # Providers default to private for this app's supported Android versions.
        has_filter = component.find('intent-filter') is not None
        exported = component.get(ANDROID + 'exported')
        if exported is None:
            exported = 'true' if has_filter and component.tag != 'provider' else 'false'
        if exported == 'false':
            continue
        if exported != 'true':
            raise ValueError(f'Cannot verify {name} exported={exported!r}')
        permission = component.get(ANDROID + 'permission', app.get(ANDROID + 'permission'))
        if component.tag == 'activity' and name == HOME:
            if permission or not any(is_home_filter(f) for f in component.findall('intent-filter')):
                raise ValueError('Launcher needs an unguarded MAIN / HOME / DEFAULT filter')
            home_found = True
        elif (component.tag, name) not in PRIVILEGED_EXPORTS:
            # Providers can have separate read/write and URI path permissions. All
            # exported providers require review regardless of their access model.
            raise ValueError(f'Unexpected exported {component.tag}: {name}')
        elif permission != PRIVILEGED_EXPORTS[component.tag, name]:
            raise ValueError(f'Unexpected permission on exported {name}: {permission!r}')

    if not home_found:
        raise ValueError('Missing exported launcher home activity')
    if len(recap_providers) != 1:
        raise ValueError('Expected exactly one recap FileProvider')
    provider = recap_providers[0]
    if (provider.get(ANDROID + 'authorities') != package + '.fileprovider' or
            provider.get(ANDROID + 'exported') != 'false' or
            provider.get(ANDROID + 'grantUriPermissions') != 'true'):
        raise ValueError('Recap FileProvider authority, exported flag or URI grants changed')
    paths = [meta.get(ANDROID + 'resource') for meta in provider.findall('meta-data')
             if meta.get(ANDROID + 'name') == 'android.support.FILE_PROVIDER_PATHS']
    accepted = {'@xml/file_paths', f'@{package}:xml/file_paths'}
    if paths_id:
        accepted.add('@ref/' + paths_id)
    if len(paths) != 1 or paths[0] not in accepted:
        raise ValueError(f'Unexpected recap FileProvider paths binding: {paths}')


def check_paths(root):
    if root.tag != 'paths' or len(root) != 1 or root[0].tag != 'cache-path':
        raise ValueError('Recap sharing must expose exactly one cache-path')
    if root[0].get('name') != 'shared' or root[0].get('path') != 'shared/':
        raise ValueError('Recap sharing must be scoped to cache/shared/')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('manifest', help='decoded release AndroidManifest.xml')
    parser.add_argument('--paths-xml', help='decoded release xml/file_paths resource')
    parser.add_argument('--paths-id', help='ID of xml/file_paths from the same APK resource table')
    args = parser.parse_args()
    try:
        check_manifest(ET.parse(args.manifest).getroot(), args.paths_id)
        if args.paths_xml:
            check_paths(ET.parse(args.paths_xml).getroot())
    except (ValueError, OSError, ET.ParseError) as error:
        sys.exit(str(error))
    print('Release permissions, exports and recap FileProvider binding passed.')
    if args.paths_xml:
        print('Packaged recap paths are confined to cache/shared/.')
