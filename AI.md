# Робота з AI (Лабораторна робота №7)

Для виконання роботи користувався AI-асистентом. Запити:

1. «Як налаштувати вбудований Jetty 12 (jetty-ee10-servlet) із фільтрами логування та централізованої обробки помилок ApiError і двома HttpServlet?»
2. «Як реалізувати потокобезпечний GenericRepository<T> із методами replace та identityOf так, щоб паралельні POST-запити з однаковим ключем давали рівно один 201 і решту 409?»
3. «Напиши інтеграційні тести JUnit 5 для REST API на порту 0 через java.net.http.HttpClient, включно з тестом паралельності та кирилицею».

**Що AI зробив неправильно або не так, як вимагає завдання, і як ви це помітили:**
1. Спочатку AI зареєстрував `ErrorHandlingFilter` перед `RequestLoggingFilter`, через що фільтр логування не бачив підсумковий статус 4xx/500 при виключенні й пропускав або невірно логував помилкові відповіді.
2. Після переходу `GenericRepository` на `ConcurrentHashMap` виклик `findByIdentity(null)` і `removeByIdentity(null)` кидав `NullPointerException`, бо `ConcurrentHashMap` забороняє `null`-ключі на відміну від `LinkedHashMap`.

**Що виправили самостійно і чому:**
1. Змінив порядок реєстрації фільтрів у `ApiServer` так, щоб `RequestLoggingFilter` був зовнішнім і гарантовано бачив остаточний статус від `ErrorHandlingFilter`.
2. Додав перевірку на `null` перед зверненням до `ConcurrentHashMap` у `findByIdentity` та `removeByIdentity`, зберігши контракт попередніх лабораторних.
