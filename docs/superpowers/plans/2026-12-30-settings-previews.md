# План: живые предпросмотры

Дизайн: [2026-12-30-settings-previews-design.md](../specs/2026-12-30-settings-previews-design.md). Ветка `feature/settings-previews`.

- [x] `PreviewMath` (чистая Java) и `Tools/test-previews.sh`: порядок вкладок, фазы кольца и свайпа, шаг в CI
- [x] Ячейки в `preferences/components/preview`: `ChatLookPreviewCell`, `ChatBoxStyleCell`, `HapticsTryCell`, `FolderSwipePreviewCell`, `MainTabsPreviewCell`
- [x] Перегруппировка «Чатов» и «Оформления», ползунки с подписью (`uSlider`), строки EN/RU
- [x] Реестр и документы
- [ ] Зелёная сборка CI: host-checks, apk full/lite/stealth; затем слияние в `main`
- [ ] Проверка на устройстве: светлая и тёмная тема, Monet, обои с градиентом, плавность прокрутки (делает пользователь)
