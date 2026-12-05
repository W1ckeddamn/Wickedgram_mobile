"""Read donor sources and rewrite five generated audit indexes in this directory."""
import collections
import json
import pathlib
import re
import subprocess
import xml.etree.ElementTree as ET

OLD = pathlib.Path('D:/100gram')
NEW = pathlib.Path(__file__).resolve().parents[2]
OUT = pathlib.Path(__file__).resolve().parent
GIT = ['git', '-c', 'safe.directory=D:/100gram', '-c', 'core.quotePath=false', '-C', str(OLD)]

def git(*args):
    return subprocess.check_output(GIT + list(args), encoding='utf-8')

def dump(name, value):
    (OUT / name).write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')

base = git('merge-base', 'HEAD', 'upstream/master').strip()
head = git('rev-parse', 'HEAD').strip()
records = []
for row in git('diff', '--no-renames', '--numstat', '-z', base, 'HEAD').split('\0'):
    if not row:
        continue
    added, deleted, path = row.split('\t', 2)
    records.append(dict(path=path, added=added, deleted=deleted))

def family(path):
    p = path.lower()
    for words, label in [
        (['hundredgramconfig', 'settingssearch', 'backupmanager', 'hundredgramsettings', 'hundredgramsubsettings', 'whatsnew'], 'Настройки поиск backup и навигация по функциям'),
        (['passcode', 'customphonekeyboard', 'codefieldcontainer', 'thepenisstuck', 'buildvars', 'privacysettings'], 'PIN duress и блокировка приложения'),
        (['vault', 'archiver', 'secretmedia', 'secretchat', 'filepathdatabase', 'autodeletemediatask'], 'Локальное хранение удаление TTL и экспорт медиа'),
        (['activitytracker', 'trackedusers', 'profilelog', 'avatarhistory', 'readhistory', 'messageseen', 'privateSeen'.lower()], 'Журналы активности профиля и прочтений'),
        (['simulator', 'bootreceiver', 'notificationsservice', 'connectionsmanager'], 'Фоновая работа и управление присутствием'),
        (['contentfilter', 'antispam', 'shadowban', 'automation', 'regex', 'mention'], 'Фильтрация автоматизация regex и упоминания'),
        (['/ai/', 'hundredgramai', 'rolesactivity', 'rolecell', 'editservice', 'aieditor'], 'AI сервисы роли и история'),
        (['translator', 'translate', 'servicesettings', 'languagedetector'], 'Перевод и определение языка'),
        (['stt', '/vosk/', 'transcribe'], 'Распознавание речи'),
        (['plugins', 'pluginsettings'], 'Движки и настройки плагинов'),
        (['feed/', 'wideposts', 'hashtagsearch', 'messagessearchadapter'], 'Лента и поиск'),
        (['nowplaying', 'playlist', 'musicactivity', 'audioplayer', 'lyrics', 'musicplayerservice'], 'Музыка плейлисты тексты и Now Playing'),
        (['pillstack', 'exchangeRates'.lower()], 'Pill Stack виджеты погода и курсы'),
        (['/camera', 'instantcamera', 'roundvideo', 'photopicker', 'photoalbumpicker', '/crop/', 'photocrop'], 'Камера кружки и кадрирование'),
        (['adblock'], 'Браузер AdBlock подписки и scriptlets'),
        (['/icons/', 'iconpacks', 'launchericon'], 'Иконпаки и иконки'),
        (['badges', 'badgealert', 'badgeeditor', 'statusbadge', 'regdate', 'joindate', 'realname', 'userinfo', 'profileactivity'], 'Профиль значки даты и имена'),
        (['haptic', 'folderswipe', 'swipeactions', '/chats/swipeaction', 'messagemenu', 'deletemymessages', 'locks'], 'Жесты контекстное меню и локальные действия'),
        (['slider', 'seekbar', 'monet', '/material/color/', 'preview', 'avatarcorners', 'stickersize', 'messagebubble', 'chatbox', 'switch.java', 'springinterpolator'], 'Визуальные стили и превью'),
        (['fileload', 'fileupload', 'networkboost', 'proxy'], 'Передача файлов и прокси'),
        (['/math/'], 'Inline математика'),
        (['notifications', 'notificationimage', 'pushlistener', 'accountnotifications'], 'Уведомления и аккаунты'),
        (['debuglog', 'jsonviewer', 'messagedetails', 'markdown', 'ipinfo', 'unsupported', 'zalgo'], 'Инструменты сообщений и диагностика'),
        (['/jni/'], 'Нативные зависимости сборка и JNI'),
    ]:
        if any(w in p for w in words):
            return label
    return 'Интеграция в Telegram и изменения штатного поведения'

sources = []
resource_refs = collections.defaultdict(list)
prefs = []
for r in records:
    path = r['path']
    if '/src/' not in path or not path.endswith(('.java', '.kt')):
        continue
    p = OLD / path
    if not p.is_file():
        sources.append(dict(**r, family=family(path), exists=False, methods=[], preferences=[]))
        continue
    lines = p.read_text(encoding='utf-8', errors='replace').splitlines()
    methods = []
    for number, line in enumerate(lines, 1):
        if re.search(r'\b(public|protected)\s+(?:static\s+)?(?:synchronized\s+)?[\w<>\[\],.? ]+\s+\w+\s*\(', line):
            methods.append(dict(line=number, declaration=line.strip()[:260]))
        for key in set(re.findall(r'R\.string\.(\w+)', line)):
            resource_refs[key].append(dict(path=path, line=number))
        for key in re.findall(r'\b(?:get|put)(?:Boolean|Int|Long|Float|String|StringSet)\(\s*"([^"\n]+)"', line):
            prefs.append(dict(key=key, path=path, line=number, context=line.strip()[:300]))
    sources.append(dict(**r, family=family(path), exists=True, lines=len(lines), methods=methods))

translations = {}
for filename in ['values/hundredgram_strings.xml', 'values-ru/hundredgram_strings.xml', 'values/strings.xml']:
    path = OLD / 'TMessagesProj/src/main/res' / filename
    if not path.exists():
        continue
    try:
        root = ET.fromstring(path.read_text(encoding='utf-8'))
    except ET.ParseError:
        continue
    for node in root:
        if node.tag == 'string' and node.get('name'):
            key = node.get('name')
            item = translations.setdefault(key, {})
            item[filename] = ''.join(node.itertext()).strip()

dump('full-diff-files.json', dict(base=base, head=head, files=records))
dump('source-inventory.json', dict(base=base, head=head, sources=sources, preference_candidates=prefs,
    note='Lexical navigation inventory, not a dynamic call graph. Resource refs include unchanged lines in modified files. Preference candidates may include LocaleController calls.'))
dump('resource-evidence.json', [dict(key=k, translations=translations.get(k, {}), references=v) for k,v in sorted(resource_refs.items())])

ui_report = ['# Настройки и действия собственных экранов 100gram', '',
    'Дополнительный контроль полноты по ресурсам собственных экранов. Таблица содержит также заголовки, подсказки, сообщения об ошибках и варианты выбора. Это не список доказанно работающих фич: исполнение и статус сопоставляются в полном реестре.', '',
    'Для каждой строки приведена одна ссылка на использование в HundredGram-экране/компоненте или Pill Stack. Полный набор ссылок хранится в resource-evidence.json.', '',
    '| Ключ | Русская надпись или fallback | Использование |', '|---|---|---|']
ui_count = 0
for key, refs in sorted(resource_refs.items()):
    own_refs = [r for r in refs if '/ui/' in r['path'] and ('HundredGram' in r['path'] or '/PillStack/' in r['path'])]
    if not own_refs:
        continue
    tr = translations.get(key, {})
    label = tr.get('values-ru/hundredgram_strings.xml') or tr.get('values/hundredgram_strings.xml') or tr.get('values/strings.xml') or key
    label = label.replace('|', '\\|').replace('\n', ' ').replace('\r', ' ')
    ref = own_refs[0]
    link = f'[{pathlib.Path(ref["path"]).name}:{ref["line"]}]({(OLD/ref["path"]).as_posix()}:{ref["line"]})'
    ui_report.append(f'| `{key}` | {label} | {link} |')
    ui_count += 1
(OUT/'CUSTOM_UI_STRINGS_RU.md').write_text('\n'.join(ui_report)+'\n', encoding='utf-8')

report = ['# Покрытие исходников 100gram', '',
    f'База сравнения `{base}` — merge-base с локальным upstream/master. Снимок форка `{head}`.', '',
    f'В diff без поиска переименований: {len(records)} путей. В Android-исходниках src Java/Kotlin: {len(sources)} путей (включая удалённые варианты приложения).', '',
    'Это навигационный реестр покрытия, а не утверждение, что каждый файл представляет отдельную функцию или прошёл динамический тест. Публичные методы, ключи и ресурсные ссылки проиндексированы в JSON. Нативные библиотеки отделены от пользовательских расширений.', '',
    '| Область | Файлов |', '|---|---|']
for label, count in collections.Counter(s['family'] for s in sources).most_common():
    report.append(f'| {label} | {count} |')
report += ['', '## Все изменённые Android исходники', '', '| Файл | Область | Добавлено / удалено строк |', '|---|---|---|']
for s in sources:
    path = s['path']
    label = f'[{path}]({(OLD/path).as_posix()})' if s['exists'] else f'`{path}` (удалён)'
    report.append(f'| {label} | {s["family"]} | {s["added"]} / {s["deleted"]} |')
(OUT/'SOURCE_COVERAGE_RU.md').write_text('\n'.join(report)+'\n', encoding='utf-8')
print(json.dumps(dict(base=base, diff_paths=len(records), source_paths=len(sources), main_java=sum(s['path'].startswith('TMessagesProj/src/main/java/') for s in sources), preference_candidates=len(prefs), resource_keys=len(resource_refs), own_ui_strings=ui_count), ensure_ascii=False))
