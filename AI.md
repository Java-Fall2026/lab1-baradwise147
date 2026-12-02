# Робота з AI (Лабораторна робота №5)

Для виконання роботи користувався AI-асистентом. Запити:

1. «Як правильно успадкувати доменні репозиторії ServiceRepository та ClientRepository від GenericRepository і додати методи сортування через Stream API?»
2. «Реалізуй Comparable<T> для BeautyService та BeautyClient з урахуванням узгодженості з equals».
3. «Напиши методи пошуку, групування через Collectors.groupingBy та тести JUnit 5 для ЛР5».

**Що AI зробив неправильно або не так, як вимагає завдання, і як ви це помітили:**
1. У `BeautyClient.compareTo()` AI спочатку порівнював лише поле `phone()`, хоча в `record` згенерований `equals()` перевіряє всі три поля (`phone`, `name`, `birthDate`), тому порушувалась узгодженість `compareTo` з `equals`.
2. У методах `ServiceRepository` та `ClientRepository`, які повертають `Optional`, AI перевіряв наявність результату через зв'язку `if (result.isPresent()) ... result.get()` для логування, хоча в умові вимагається уникати такого стилю.

**Що виправили самостійно і чому:**
1. Переписав `compareTo` у `BeautyClient` через ланцюжок `Comparator.comparing(BeautyClient::name).thenComparing(BeautyClient::birthDate).thenComparing(BeautyClient::phone)`, щоб `compareTo == 0` гарантовано збігався з `equals() == true`.
2. Замінив перевірку `isPresent() + get()` на `result.ifPresentOrElse(...)`, а в `Main` розпакував відсутні значення через `map().orElse()` та `orElseGet()`.
