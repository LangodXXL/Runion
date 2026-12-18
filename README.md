## Запуск Runion для проверки

Нужны JDK 21, Android SDK проекта, PostgreSQL и RabbitMQ. Создайте пустую базу PostgreSQL с отдельным пользователем и настройте учётную запись RabbitMQ с правами на виртуальный хост. Ktor применяет SQL-миграции при старте.

```bash
export DATABASE_URL='jdbc:postgresql://127.0.0.1:5432/runion'
export DATABASE_USER='runion'
read -rsp 'Пароль PostgreSQL: ' DATABASE_PASSWORD
export DATABASE_PASSWORD
printf '\n'
read -rsp 'AMQP URL c учётными данными: ' RABBITMQ_URL
export RABBITMQ_URL
printf '\n'
export HOST=127.0.0.1
export PORT=8080
./gradlew :server:run
```

Для Android по USB выполните `adb reverse tcp:8080 tcp:8080` и запустите конфигурацию `:app:androidApp` с вариантом `debug` в Android Studio. На iOS симуляторе откройте проект `app/iosApp` в Xcode на macOS. Базовый URL задаётся свойством Koin `runion.baseUrl` и по умолчанию указывает на `http://localhost:8080/`.

Для проверки зарегистрируйте двух пользователей, добавьте их в контакты, создайте комнату и подключите обоих. Отправьте текст, изображение и файл. При проверке на одном устройстве удобно использовать второй клиент в отдельном профиле или тест двух репозиториев:

```bash
./gradlew :app:shared:connectedAndroidDeviceTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.solyakov.runion.MessengerIntegrationTest
```

Секретные комнаты существуют до закрытия комнаты или выключения сервера. Полученная переписка хранится в локальной SQLite. Debug-конфигурация разрешает HTTP для локальной проверки через USB.
