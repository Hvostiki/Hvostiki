# Hvostiki (Хвостики)

Парный тамагочи: один питомец на двоих. Кормите, играйте, мойте и укладывайте его вместе —
или он умрёт от запустения. Смерть — событие, а не баг: питомец остаётся в мемориале.

> Демо (60 с): два телефона → код-инвайт → совместная забота → realtime-синк → смерть от neglect.
> _(ссылка на видео будет добавлена перед питчем)_

## Возможности

- Общий питомец у пары: инвайт-код живёт 5 минут, вход по подтверждению хоста.
- Offline-first: действия пишутся локально (Room) и синхронизируются при появлении сети.
- Виртуальный decay: питомец стареет в реальном времени, даже когда приложения закрыты.
- Уведомления о критических статах и смерти; восстановление алармов после reboot/update.
- Мемориал и наследие (в разработке), ежедневки и характеры (roadmap).
- RU / EN, per-app language, accessibility.

## Стек

Kotlin 2.5 · Jetpack Compose (Material 3) · Clean Architecture (feature-first) ·
Hilt · Room · WorkManager · DataStore · Firebase Auth / Firestore / Remote Config / Crashlytics ·
type-safe navigation · detekt · GitHub Actions CI/CD.

## Архитектура

`presentation → domain → data` внутри каждой фичи; домен не зависит от Android SDK.
DTO — антикоррозийный слой между Firestore и Room. Firestore rules — серверный контракт
(state-machine пары A–I, кросс-чеки pet↔pair, noResurrect, серверное время инвайтов).
Decay считается от per-stat якорей, независимых от LWW-версии документа.

## Сборка

1. JDK 17+, Android SDK 37.
2. Положить `app/google-services.json` (из Firebase console).
3. Для release-подписи: `keystore.properties` в корне по образцу `keystore.properties.example`.
4. `./gradlew assembleDebug`.

## CI/CD

- `ci.yml`: lint + detekt + unit-тесты + debug APK на push/PR.
- `cd.yml`: тег `v*` → подписанные APK/AAB → GitHub Releases.

## Приватность

`allowBackup=false` (бэкап и device-transfer исключены полностью), email не хранится в профиле,
cleartext-трафик запрещён, компоненты не экспортированы. Privacy policy URL — перед релизом.

## Лицензия

Proprietary. All rights reserved. Код открыт для просмотра; переиспользование и распространение
без письменного согласия автора запрещены.

## Roadmap

Чат пары → анимации/характеры/комната → мини-игры (соло и кооп) → web/API → коллаборации.

## Contact

GitHub Issues / TG: @bobryanskiy
