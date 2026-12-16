# Календарь напоминаний • 1.0.11

Android 8+ • Java 17 • compileSdk и targetSdk 35 • ru.dharma.calendar • versionCode 26.

Этот снимок объединяет оформление «Классика» и оптимизацию поиска по всем годам. Адрес обновлений берётся из GITHUB_REPOSITORY во время сборки. Вне GitHub Actions кнопка открывает главную страницу GitHub.

## Выпуск

1. Настройте два секрета репозитория — CALENDAR_SIGNING_PEM_B64 (Base64 всего PEM с зашифрованным закрытым ключом и сертификатом) и CALENDAR_SIGNING_PASSWORD (пароль PEM). В Variables добавьте CALENDAR_CERT_SHA256 — 64 цифры и буквы SHA-256 сертификата в DER. Не коммитьте файл ключа.
2. Откройте Actions → Calendar Android → Run workflow → main. После успешных тестов в Artifacts появится calendar-apk. В архиве находятся APK, SHA256SUMS.txt и verification.txt. Сверяйте сертификат с сохранённым отпечатком. Запуски push проверяют код и не создают установочный APK.
3. С новым сертификатом потребуется однократный перенос данных через резервную копию. Для следующих обновлений сохраняйте имя пакета и ключ, повышайте versionCode, меняйте versionName и актуализируйте releaseMetadataAndAboutScreen.

Инструкция для разработчика находится в файле START.md. Исторические файлы исходного проекта вынесены в Git-историю.
