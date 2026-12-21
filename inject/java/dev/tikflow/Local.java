package dev.tikflow;

import java.util.HashMap;
import java.util.Map;

/**
 * The words of the interface that were written in Russian where they are used.
 *
 * Most of what the mod says is in {@link Text}, in three languages. A good
 * deal of what arrived with 2.0 was not: it was Russian, typed straight into
 * the screen that shows it, so a phone set to English or Ukrainian got a
 * settings screen in two languages at once. Those words are looked up here by
 * the Russian they were written in, which is what the code still holds --
 * `Local.of("Назад")` -- and which is what comes back when the phone is
 * Russian, or when nobody has translated a line yet.
 */
final class Local {

    private Local() {}

    /** Russian -> Ukrainian, English. */
    private static final Map<String, String[]> BOOK = new HashMap<String, String[]>();

    static String of(String russian) {
        int language = Text.language3();
        if (language == 0 || russian == null) return russian;
        String[] said = BOOK.get(russian);
        return said == null ? russian : said[language - 1];
    }

    private static void add(String russian, String ukrainian, String english) {
        BOOK.put(russian, new String[] {ukrainian, english});
    }

    static {
        add("Батарея, декодеры, сеть, память и отклик", "Батарея, декодери, мережа, пам'ять та відгук", "Battery, decoders, network, memory and haptics");
        add("Акцент и тема", "Акцент і тема", "Accent and theme");
        add("Акцент меняет цвет кнопок и вкладок. Тема настраивается отдельно.", "Акцент змінює колір кнопок і вкладок. Тема налаштовується окремо.", "Accent changes button and tab colors. Theme is configured separately.");
        add("JSON-отчёт", "JSON-звіт", "JSON report");
        add("Дополнительно", "Додатково", "Extras");
        add("Премиальный виброотклик и тактильные эффекты", "Преміальний вібровідгук і тактильні ефекти", "Premium haptics and tactile effects");
        add("Тема, акцент, падающий снег и размытие в движении.", "Тема, акцент, падаючий сніг і розмиття в русі.", "Theme, accent, falling snow, and motion blur.");
        add("Вид профиля, аккаунт и репосты.", "Вигляд профілю, акаунт і репости.", "Profile look, account, and reposts.");
        add("Лента, видео, защита экрана и регион.", "Стрічка, відео, захист екрана та регіон.", "Feed, video, screen protection, and region.");
        add("Скачивание, чистые ссылки, копии настроек и диагностика.", "Завантаження, чисті посилання, копії налаштувань і діагностика.", "Downloads, clean links, settings backups, and diagnostics.");
        add("Версия, автор и информация о моде.", "Версія, автор та інформація про мод.", "Version, author, and mod info.");
        add("Режим призрака, автопродление серий и уведомления мода.", "Режим привида, автопродовження серій і сповіщення мода.", "Ghost mode, streak auto-renewal, and mod notifications.");
        add("Тема, акцент, снег и размытие", "Тема, акцент, сніг і розмиття", "Theme, accent, snow, and blur");
        add("Лента, видео, защита экрана и регион", "Стрічка, відео, захист екрана та регіон", "Feed, video, screen protection, and region");
        add("Скачивание, чистые ссылки, копии и диагностика", "Завантаження, чисті посилання, копії та діагностика", "Downloads, clean links, backups, and diagnostics");
        add("Призрак, серии и уведомления", "Привид, серії та сповіщення", "Ghost mode, streaks, and notifications");
        add("Премиальный виброотклик и экспериментальные функции", "Преміальний вібровідгук та експериментальні функції", "Premium haptics and experimental features");
        add("Премиальный виброотклик", "Преміальний вібровідгук", "Premium haptic feedback");
        add("Глубокий линейный виброотклик для Oppo, OnePlus, Vivo, Samsung и Android HD. Если в Оптимизации включено отключение вибрации, оно временно ставится на паузу и возвращается при выключении.", "Глибокий лінійний вібровідгук для Oppo, OnePlus, Vivo, Samsung та Android HD. Якщо в Оптимізації ввімкнено вимкнення вібрації, воно тимчасово ставиться на паузу й повертається після вимкнення.", "Deep linear-motor haptics for Oppo, OnePlus, Vivo, Samsung and Android HD. If Optimization's disable-haptics option is on, it pauses while this engine is active and restores when turned off.");
        add("Движок", "Рушій", "Engine");
        add("Мягкий", "М'який", "Soft");
        add("Средний", "Середній", "Balanced");
        add("Глубокий", "Глибокий", "Deep");
        add("Проверить отклик: Лайк", "Перевірити відгук: Лайк", "Test haptic: Like");
        add("Двойной импульс линейного мотора", "Подвійний імпульс лінійного мотора", "Dual linear-motor pulse");
        add("Двойной клик для лайка", "Подвійний клік для лайку", "Double-tap to like");
        add("Два быстрых нажатия по комментарию ставят ему лайк.", "Два швидких натискання по коментарю ставлять йому лайк.", "Double-tap a comment to like it.");
        add("Проверить отклик: Щелчок", "Перевірити відгук: Клацання", "Test haptic: Click");
        add("Чёткий тактильный клик", "Чіткий тактильний клік", "Crisp tactile click");
        add("Проверить отклик: Успех", "Перевірити відгук: Успіх", "Test haptic: Success");
        add("Двухступенчатый отклик подтверждения", "Двоступеневий відгук підтвердження", "Two-stage confirmation pulse");
        add("Вибромотор не обнаружен", "Вібромотор не виявлено", "No vibrator detected");
        add("Сегодня", "Сьогодні", "Today");
        add("Вчера", "Вчора", "Yesterday");
        add("сброс в 00:00", "скидання о 00:00", "resets at 00:00");
        add("За 7 дней", "За 7 днів", "Last 7 days");
        add("Нажмите на столбик для деталей", "Натисніть на стовпчик для деталей", "Tap a bar for details");
        add("Нажмите снова, чтобы показать итог", "Натисніть знову, щоб показати підсумок", "Tap again to show total");
        add("на зарядке", "на зарядці", "charging");
        add("видео: ", "відео: ", "videos: ");
        add("сегодня", "сьогодні", "today");
        add("Падающий снег", "Падаючий сніг", "Falling snow");
        add("Мелкие белые снежинки поверх всего интерфейса", "Дрібні білі сніжинки поверх усього інтерфейсу", "Small white snowflakes across the entire UI");
        add("Подписчики", "Підписники", "Followers");
        add("Активность", "Активність", "Activity");
        add("Система", "Система", "System");
        add("Монетизация", "Монетизація", "Monetization");
        add("Новый чат", "Новий чат", "New chat");
        add("Чаты", "Чати", "Chats");
        add("Откройте входящие ещё раз", "Відкрийте вхідні ще раз", "Reopen your inbox");
        add("Изменить", "Редагувати", "Edit");
        add("Поделиться", "Поділитися", "Share");
        add("нажми на имя · зажми, чтобы открыть ссылку", "натисни на ім’я · утримуй, щоб відкрити посилання", "tap a name · hold to open the link");
        add("Мои значки", "Мої значки", "My badges");
        add("Получить", "Отримати", "Get");
        add("Уже у тебя", "Вже в тебе", "Already yours");
        add("Поддержать разработку TikFlow. Вместе со значком даётся золотая рамка на аватарку и градиент ника.", "Підтримати розробку TikFlow. Разом зі значком дається золота рамка на аватарку й градієнт ніка.", "Support the making of TikFlow. The badge comes with a golden frame for your avatar and a gradient nick.");
        add("Поддержать", "Підтримати", "Support");
        add("Сейчас у тебя монет: ", "Зараз у тебе монет: ", "Your coins now: ");
        add("Накопить 75 000 монет в Деп калькуляторе и купить на них значок.", "Накопичити 75 000 монет у Деп калькуляторі й купити за них значок.", "Save up 75,000 coins in the Dep Calculator and buy the badge with them.");
        add("Открыть калькулятор", "Відкрити калькулятор", "Open the calculator");
        add("Зарегистрироваться в TikFlow Chat, худшей соцсети на свете, и заработать там 30 💎 за посты. Потом взять код в настройках аккаунта TikFlow Chat и ввести его здесь. Только для личных аккаунтов, не каналов и не ботов.", "Зареєструватися в TikFlow Chat, найгіршій соцмережі на світі, і заробити там 30 💎 за пости. Потім узяти код у налаштуваннях акаунта TikFlow Chat і ввести його тут. Лише для особистих акаунтів, не каналів і не ботів.", "Sign up to TikFlow Chat, the worst social network in the world, and earn 30 💎 there with your posts. Then take the code from your TikFlow Chat account settings and type it in here. Personal accounts only, not channels or bots.");
        add("Ввести код", "Ввести код", "Enter the code");
        add("Открыть TikFlow Chat", "Відкрити TikFlow Chat", "Open TikFlow Chat");
        add("Код из TikFlow Chat", "Код із TikFlow Chat", "The code from TikFlow Chat");
        add("Его показывает TikFlow Chat в настройках, в разделе «Аккаунт»: «Привязать TikFlow». Код живёт 15 минут.", "Його показує TikFlow Chat у налаштуваннях, у розділі «Акаунт»: «Прив'язати TikFlow». Код живе 15 хвилин.", "TikFlow Chat shows it in its settings, under Account: Link TikFlow. A code lasts 15 minutes.");
        add("Получить значок", "Отримати значок", "Get the badge");
        add("В коде 6 букв и цифр", "У коді 6 літер і цифр", "The code is 6 letters and digits");
        add("Значок «Выжил в TikFlow Chat» твой", "Значок «Вижив у TikFlow Chat» твій", "The Survived TikFlow Chat badge is yours");
        add("Не получилось, попробуй ещё раз", "Не вийшло, спробуй ще раз", "That didn't work, try again");
        add("Ссылки в комментариях", "Посилання в коментарях", "Links in comments");
        add("Адреса в комментариях становятся голубыми, и по ним можно нажать.", "Адреси в коментарях стають блакитними, і на них можна натиснути.", "Addresses in comments turn blue, and you can tap them.");
        add("Нечем открыть ссылку", "Немає чим відкрити посилання", "Nothing can open this link");
        add("Подключить TikFlowCode?", "Підключити TikFlowCode?", "Connect TikFlowCode?");
        add("Агент TikFlowCode сможет ставить плагины в TikTok, смотреть экраны, нажимать и читать журнал, чтобы писать плагины за тебя.\n\nПлагин работает внутри TikTok со всеми его правами, в том числе с твоим аккаунтом, поэтому подключай, только если доверяешь модели, с которой работаешь. Отключить можно в настройках мода, в разделе «Плагины».", "Агент TikFlowCode зможе ставити плагіни в TikTok, дивитися екрани, натискати й читати журнал, щоб писати плагіни за тебе.\n\nПлагін працює всередині TikTok з усіма його правами, зокрема з твоїм акаунтом, тому підключай, лише якщо довіряєш моделі, з якою працюєш. Вимкнути можна в налаштуваннях мода, у розділі «Плагіни».", "TikFlowCode's agent will be able to install plugins in TikTok, look at screens, tap and read the log, to write plugins for you.\n\nA plugin runs inside TikTok with all its rights, your account included, so connect only if you trust the model you work with. You can disconnect in the mod's settings, under Plugins.");
        add("Подключить", "Підключити", "Connect");
        add("Рамки аватарки", "Рамки аватарки", "Avatar frames");
        add("Рамка вокруг аватарки, её видят все с модом", "Рамка навколо аватарки, її бачать усі з модом", "A frame round your avatar, for everyone with the mod");
        add("Точки на экране, чтобы не тошнило в дороге", "Крапки на екрані, щоб не нудило в дорозі", "Dots on the screen so you don't get sick on the road");
        add("Пока рамок нет. Рамка приходит вместе со значком: золотая за значок поддержавшего.", "Поки рамок немає. Рамка приходить разом зі значком: золота за значок того, хто підтримав.", "No frames yet. A frame comes with a badge: the golden one with the supporter badge.");
        add("Рамка одна: включишь другую, эта снимется. Её видят все, у кого TikFlow 2.2.1 или новее.", "Рамка одна: увімкнеш іншу, ця зніметься. Її бачать усі, у кого TikFlow 2.2.1 або новіший.", "One frame at a time: turn on another and this one comes off. Everyone with TikFlow 2.2.1 or later sees it.");
        add("Сохранять удалённые сообщения", "Зберігати видалені повідомлення", "Keep deleted messages");
        add("Если собеседник удалит сообщение, у тебя оно останется, только станет полупрозрачным. Только те, что успели дойти до телефона.", "Якщо співрозмовник видалить повідомлення, у тебе воно залишиться, тільки стане напівпрозорим. Лише ті, що встигли дійти до телефона.", "If someone deletes a message, you keep it, just see-through. Only those that reached the phone first.");
        add("Защита от укачивания", "Захист від заколисування", "Motion sickness protection");
        add("Точки по краям экрана двигаются вместе с машиной, как на iPhone. Глазам становится понятно, что ты едешь, и меньше укачивает. Когда телефон не двигается, точки исчезают.", "Крапки по краях екрана рухаються разом з машиною, як на iPhone. Очам стає зрозуміло, що ти їдеш, і менше заколисує. Коли телефон не рухається, крапки зникають.", "Dots on the screen's edges move with the car, as on an iPhone. Your eyes can tell you're moving, and it makes you less sick. When the phone is still, they go.");
        add("Записывать подвисания", "Записувати підвисання", "Record stutters");
        add("Нужно, только если присылаешь отчёт о лагах. Пока включено, немного тратит батарею.", "Потрібно, лише якщо надсилаєш звіт про лаги. Поки ввімкнено, трохи витрачає батарею.", "Only needed when you send a lag report. While on, it costs a little battery.");
        add("Как буквы появляются", "Як літери з'являються", "How letters appear");
        add("мягко", "м'яко", "soft");
        add("резко", "різко", "sharp");
        add("Спонсор-блок", "Спонсор-блок", "Sponsor block");
        add("Куски, где автор что-то рекламирует, пропускаются сами, а вернуться можно кнопкой «Вернуть». Отметить рекламу: зажми «Поделиться» и выбери «Отметить рекламу». Нужен подтверждённый аккаунт.", "Шматки, де автор щось рекламує, пропускаються самі, а повернутися можна кнопкою «Повернути». Позначити рекламу: затисни «Поділитися» й вибери «Позначити рекламу». Потрібен підтверджений акаунт.", "Parts where the author advertises something are skipped, and “Back” takes you back. To mark one, hold Share and choose “Mark an advert”. A confirmed account is needed.");
        add("Выключи, если хочешь только видеть рекламу на шкале.", "Вимкни, якщо хочеш лише бачити рекламу на шкалі.", "Turn it off to only see adverts on the bar.");
        add("Одну и ту же рекламу вставляют во много роликов. Мод узнаёт её по звуку, даже если в этом ролике её никто не отмечал. Для этого он ещё раз скачивает лёгкую версию ролика.", "Одну й ту саму рекламу вставляють у багато роликів. Мод упізнає її за звуком, навіть якщо в цьому ролику її ніхто не позначав. Для цього він ще раз завантажує легку версію ролика.", "The same advert is put into many videos. The mod knows it by its sound even where nobody marked it. For that it fetches a light copy of the video once more.");
        add("По звуку и на мобильном интернете", "За звуком і на мобільному інтернеті", "By sound on mobile data too");
        add("Без этого по звуку ищется только на Wi-Fi. Лёгкая версия ролика весит обычно от 1 до 3 МБ.", "Без цього за звуком шукається лише на Wi-Fi. Легка версія ролика важить зазвичай від 1 до 3 МБ.", "Without it, sound is listened to on Wi-Fi only. A light copy of a video is usually 1 to 3 MB.");
        add("Искать рекламу по звуку", "Шукати рекламу за звуком", "Find adverts by their sound");
        add("Одну и ту же рекламу вставляют во много роликов. Мод узнаёт её по звуку, даже если в этом ролике её никто не отмечал. Работает только по Wi-Fi: мод ещё раз скачивает лёгкую версию ролика.", "Одну й ту саму рекламу вставляють у багато роликів. Мод упізнає її за звуком, навіть якщо в цьому ролику її ніхто не позначав. Працює лише через Wi-Fi: мод ще раз завантажує легку версію ролика.", "The same advert is put into many videos. The mod knows it by its sound even where nobody marked it. Only on Wi-Fi: the mod fetches a light copy of the video once more.");
        add("Потяни красные края к началу и концу рекламы и нажми ▶, чтобы послушать кусок.", "Потягни червоні краї до початку й кінця реклами й натисни ▶, щоб послухати шматок.", "Drag the red edges to where the advert starts and ends, and press ▶ to hear that part.");
        add("Играет", "Грає", "Playing");
        add("Секунду, видео ещё загружается", "Секунду, відео ще завантажується", "One moment, the video is still loading");
        add("Потяни красные края к началу и концу рекламы.", "Потягни червоні краї до початку й кінця реклами.", "Drag the red edges to where the advert starts and ends.");
        add("Кадры не загрузились", "Кадри не завантажилися", "The frames did not load");
        add("Загружаю кадры…", "Завантажую кадри…", "Loading frames…");
        add("Начало", "Початок", "Start");
        add("Конец", "Кінець", "End");
        add("Реклама", "Реклама", "Advert");
        add("Отметить рекламу", "Позначити рекламу", "Mark an advert");
        add("Где автор рекламирует что-то в видео", "Де автор щось рекламує у відео", "Where the author advertises something");
        add("Реклама в видео", "Реклама у відео", "Adverts in videos");
        add("Пропуск рекламы, которую читают авторы", "Пропуск реклами, яку читають автори", "Skipping adverts authors read out");
        add("Пропускать рекламу", "Пропускати рекламу", "Skip adverts");
        add("Куски, где автор рекламирует что-то, пропускаются сами, а вернуться можно кнопкой «Вернуть». Отметить рекламу: зажми «Поделиться» и выбери «Отметить рекламу». Нужен подтверждённый аккаунт.", "Шматки, де автор щось рекламує, пропускаються самі, а повернутися можна кнопкою «Повернути». Позначити рекламу: затисни «Поділитися» й вибери «Позначити рекламу». Потрібен підтверджений акаунт.", "Parts where the author advertises something are skipped, and “Back” takes you back. To mark one, hold Share and choose “Mark an advert”. A confirmed account is needed.");
        add("Показывать рекламу красным на шкале", "Показувати рекламу червоним на шкалі", "Show adverts red on the bar");
        add("Реклама пропущена", "Рекламу пропущено", "Advert skipped");
        add("Вернуть", "Повернути", "Back");
        add("Включи это видео и попробуй ещё раз", "Увімкни це відео й спробуй ще раз", "Play this video and try again");
        add("Нужен подтверждённый аккаунт", "Потрібен підтверджений акаунт", "A confirmed account is needed");
        add("Отмечать рекламу могут только подтверждённые аккаунты. Подтвердить можно в настройках мода, в разделе «Значки».", "Позначати рекламу можуть лише підтверджені акаунти. Підтвердити можна в налаштуваннях мода, у розділі «Значки».", "Only confirmed accounts can mark adverts. Confirm yours in the mod’s settings, under Badges.");
        add("Где реклама", "Де реклама", "Where the advert is");
        add("Двигай ползунки к началу и концу рекламы. Видео перематывается за ними.", "Рухай повзунки до початку й кінця реклами. Відео перемотується за ними.", "Move the handles to where the advert starts and ends. The video follows them.");
        add("Это не реклама", "Це не реклама", "Not an advert");
        add("Отправить", "Надіслати", "Send");
        add("Спасибо, учтём", "Дякуємо, врахуємо", "Thanks, noted");
        add("Готово, реклама будет пропускаться", "Готово, реклама пропускатиметься", "Done, the advert will be skipped");
        add("Спасибо! Реклама начнёт пропускаться, когда её отметят ещё несколько человек", "Дякуємо! Реклама почне пропускатися, коли її позначать ще кілька людей", "Thanks! It will be skipped once a few more people mark it");
        add("Сначала подтверди аккаунт в разделе «Значки»", "Спершу підтверди акаунт у розділі «Значки»", "Confirm your account under Badges first");
        add("Слишком много отметок, попробуй позже", "Забагато позначок, спробуй пізніше", "Too many marks, try later");
        add("Не получилось отправить, попробуй позже", "Не вдалося надіслати, спробуй пізніше", "Could not send, try later");
        add("с", "з", "from");
        add("до", "до", "to");
        add("пропущено", "пропущено", "skipped");
        add("в сети", "в мережі", "online");
        add("был(а) давно", "був(-ла) давно", "seen a while ago");
        add("ты тут?", "ти тут?", "you there?");
        add("Прочитано", "Прочитано", "Seen");
        add("Отправлено", "Надіслано", "Sent");
        add("Основные", "Основні", "Primary");
        add("Друзья", "Друзі", "Friends");
        add("Учёба", "Навчання", "School");
        add("привет, это я", "привіт, це я", "hi, it’s me");
        add("Репосты", "Репости", "Reposts");
        add("Понятно", "Зрозуміло", "Got it");
        add("Прячь, двигай и перекрашивай что угодно", "Ховай, рухай і перефарбовуй що завгодно", "Hide, move and recolour anything");
        add("Буквы пружинят, пока печатаешь", "Літери пружинять, поки друкуєш", "Letters bounce as you type");
        add("Удалить все репосты разом", "Видалити всі репости разом", "Remove all reposts at once");
        add("Нажми на что угодно в TikTok, чтобы спрятать, сдвинуть или перекрасить", "Натисни на що завгодно в TikTok, щоб сховати, зсунути чи перефарбувати", "Tap anything in TikTok to hide, move or recolour it");
        add("Работает в комментариях и сообщениях.", "Працює в коментарях і повідомленнях.", "Works in comments and messages.");
        add("Все репосты пропадут из профиля", "Усі репости зникнуть із профілю", "Every repost leaves your profile");
        add("Чтобы добавить чат в папку, зажми его и выбери «Добавить в папку».", "Щоб додати чат до папки, затисни його й вибери «Додати до папки».", "To put a chat in a folder, hold it and choose “Add to folder”.");
        add("Никто не увидит, что ты в сети, читаешь или печатаешь, смотрел историю или профиль. «В сети» спрячется после перезапуска TikTok.", "Ніхто не побачить, що ти в мережі, читаєш чи друкуєш, дивився історію чи профіль. «В мережі» сховається після перезапуску TikTok.", "Nobody will see that you are online, reading or typing, or that you looked at their story or profile. Being online hides after TikTok restarts.");
        add("Все", "Усі", "All");
        add("ПОЗИЦИЯ", "ПОЗИЦІЯ", "POSITION");
        add("центр", "центр", "centre");
        add("сдвиг", "зсув", "offset");
        add("шаг", "крок", "step");
        add("Длинные комментарии", "Довгі коментарі", "Long comments");
        add("Призрак", "Привид", "Ghost");
        add("Режим призрака", "Режим привида", "Ghost mode");
        add("TikTok не узнает, что ты в сети, прочитал чат, печатаешь или смотрел историю и профиль. Чтобы скрыть «в сети», после включения перезапусти приложение.",
                "TikTok не дізнається, що ти в мережі, прочитав чат, друкуєш чи дивився історію та профіль. Щоб приховати «в мережі», після ввімкнення перезапусти застосунок.",
                "TikTok will not learn that you are online, have read a chat, are typing, or have seen a story or a profile. To hide being online, restart the app after switching it on.");
        add("Не показывать «в сети»", "Не показувати «в мережі»", "Do not show as online");
        add("Не отправлять «прочитано»", "Не надсилати «прочитано»", "Do not send read receipts");
        add("Не отправлять «печатает»", "Не надсилати «друкує»", "Do not send typing");
        add("Не отмечать просмотр историй", "Не позначати перегляд історій", "Do not mark stories as seen");
        add("Не отмечать посещение профилей", "Не позначати відвідування профілів", "Do not mark profile visits");
        add("Входящие: что скрыть", "Вхідні: що приховати", "Inbox: what to hide");
        add("Скрыть полосу историй целиком", "Приховати смугу історій повністю", "Hide the whole stories strip");
        add("Скрыть «Создать» (свою историю)", "Приховати «Створити» (свою історію)", "Hide “Create” (your own story)");
        add("Скрыть истории друзей", "Приховати історії друзів", "Hide friends' stories");
        add("Скрыть эфиры", "Приховати ефіри", "Hide LIVE");
        add("Скрыть виджет и суперподписку в полосе", "Приховати віджет і суперпідписку в смузі", "Hide the widget and super subscription in the strip");
        add("Скрыть заметки над аватарками", "Приховати нотатки над аватарками", "Hide notes over avatars");
        add("Скрыть «Ваши вероятные знакомые»", "Приховати «Ваші ймовірні знайомі»", "Hide “People you may know”");
        add("Изменённые", "Змінені", "Changed");
        add("Изменённых элементов нет", "Змінених елементів немає", "Nothing has been changed");
        add("Вернуть как было", "Повернути як було", "Put back as it was");
        add("скрыт", "приховано", "hidden");
        add("сдвинут", "зсунуто", "moved");
        add("размер", "розмір", "size");
        add("цвет", "колір", "colour");
        add("вложенный / родитель", "вкладений / батьківський", "inner / parent");
        add("Анимация набора", "Анімація набору", "Typing animation");
        add("Буквы появляются плавно, пока вы печатаете, в комментариях и сообщениях.", "Літери з'являються плавно, поки ви друкуєте, у коментарях і повідомленнях.", "Letters appear smoothly as you type, in comments and messages.");
        add("Анимация набора текста", "Анімація набору тексту", "Typing animation");
        add("Буквы появляются с размытием, курсор плывёт, стёртое рассыпается. Анимация от @mihailkotovski и @mishabotov.",
                "Літери з'являються з розмиттям, курсор пливе, стерте розсипається. Анімація від @mihailkotovski і @mishabotov.",
                "Letters fade in with a blur, the cursor glides, erased letters crumble. Animation by @mihailkotovski and @mishabotov.");
        add("Настроить анимацию", "Налаштувати анімацію", "Set up the animation");
        add("Цвет акцента", "Колір акценту", "Accent colour");
        add("Страна невыученных уроков", "Країна невивчених уроків", "Land of Unlearned Lessons");
        add("Атлантида", "Атлантида", "Atlantis");
        add("Чистые ссылки", "Чисті посилання", "Clean links");
        add("Ссылки на видео без меток", "Посилання на відео без міток", "Video links without tags");
        add("Ссылки без слежки", "Посилання без стеження", "Links without tracking");
        add("«Копировать ссылку» даёт голый адрес видео: без метки, кто поделился, и без «ответь другу» у того, кто откроет.", "«Копіювати посилання» дає голу адресу відео: без мітки, хто поділився, і без «відповідай другу» в того, хто відкриє.", "Copy link gives the bare address of the video: no tag saying who shared it, no \"reply to your friend\" for whoever opens it.");
        add("тыс.", "тис.", "K");
        add("млн", "млн", "M");
        add("млрд", "млрд", "B");
        add("Поделиться статистикой", "Поділитися статистикою", "Share the stats");
        add("Загружаю…", "Завантажую…", "Loading…");
        add("Истории пока мало: точки добавляются,", "Історії поки мало: точки додаються,", "Not much history yet: points are added");
        add("когда ролик смотрят люди с TikFlow.", "коли ролик дивляться люди з TikFlow.", "when people with TikFlow watch it.");
        add("назад", "тому", "ago");
        add("в час", "на годину", "an hour");
        add("Динамика", "Динаміка", "Over time");
        add("Комменты", "Коменти", "Comments");
        add("Подробно", "Докладно", "Details");
        add("фото", "фото", "photos");
        add("Моушен блюр", "Моушн блюр", "Motion blur");
        add("Размытие всего, что движется", "Розмиття всього, що рухається", "Blur on everything that moves");
        add("Статистика видео", "Статистика відео", "Video stats");
        add("Подробные цифры любого ролика", "Докладні цифри будь-якого ролика", "Detailed numbers of any video");
        add("Всё, что листается, размывается по направлению движения: лента, профиль, чаты, комментарии. Видео после включения размывается со следующего запуска TikTok.", "Усе, що гортається, розмивається за напрямком руху: стрічка, профіль, чати, коментарі. Відео після ввімкнення розмивається з наступного запуску TikTok.", "Whatever scrolls is blurred along its motion: the feed, profiles, chats, comments. Videos blur from the next start of TikTok.");
        add("Нужен Android 12 или новее.", "Потрібен Android 12 або новіший.", "Needs Android 12 or later.");
        add("Сила", "Сила", "Strength");
        add("Кнопка статистики у видео", "Кнопка статистики біля відео", "Stats button on videos");
        add("Круглая кнопка слева от «Поделиться»: просмотры, вовлечённость, время, файл. У любых видео, не только своих.", "Кругла кнопка ліворуч від «Поділитися»: перегляди, залученість, час, файл. Біля будь-яких відео, не лише своїх.", "A round button left of Share: views, engagement, time, file. On any video, not only yours.");
        add("Видео ещё не загрузилось", "Відео ще не завантажилося", "The video has not loaded yet");
        add("подписчиков", "підписників", "followers");
        add("Просмотры", "Перегляди", "Views");
        add("в час с публикации", "на годину від публікації", "an hour since posting");
        add("Реакции", "Реакції", "Reactions");
        add("Лайки", "Вподобання", "Likes");
        add("Комментарии", "Коментарі", "Comments");
        add("Поделились", "Поділилися", "Shared");
        add("Сохранили", "Зберегли", "Saved");
        add("Скачали", "Завантажили", "Downloaded");
        add("Пересылки", "Пересилання", "Forwards");
        add("Вовлечённость", "Залученість", "Engagement");
        add("Лайкнули", "Вподобали", "Liked");
        add("Прокомментировали", "Прокоментували", "Commented");
        add("Комментов на 100 лайков", "Коментарів на 100 вподобань", "Comments per 100 likes");
        add("Просмотров на подписчика", "Переглядів на підписника", "Views per follower");
        add("Публикация", "Публікація", "Posting");
        add("Опубликовано", "Опубліковано", "Posted");
        add("мин", "хв", "min");
        add("ч", "год", "h");
        add("дн", "дн", "d");
        add("Прошло", "Минуло", "Ago");
        add("Лайков в час", "Вподобань на годину", "Likes an hour");
        add("Регион", "Регіон", "Region");
        add("Язык описания", "Мова опису", "Caption language");
        add("да", "так", "yes");
        add("Сделано с ИИ", "Зроблено з ШІ", "Made with AI");
        add("Хэштеги", "Хештеги", "Hashtags");
        add("Файл", "Файл", "File");
        add("Фото в карусели", "Фото в каруселі", "Photos in the carousel");
        add("Длительность", "Тривалість", "Length");
        add("Разрешение", "Роздільність", "Resolution");
        add("Качество", "Якість", "Quality");
        add("Битрейт", "Бітрейт", "Bitrate");
        add("Мбит/с", "Мбіт/с", "Mbit/s");
        add("Вариантов качества", "Варіантів якості", "Quality options");
        add("Формат", "Формат", "Format");
        add("Звук", "Звук", "Sound");
        add("Ссылка", "Посилання", "Link");
        add("Пиратская республика", "Піратська республіка", "Pirate Republic");
        add("Страна", "Країна", "Country");
        add("Поиск страны", "Пошук країни", "Find a country");
        add("Ничего не нашлось", "Нічого не знайшлося", "Nothing found");
        add("Эффекты, курсор, искры и превью", "Ефекти, курсор, іскри й превʼю", "Effects, cursor, sparks and preview");
        add("Размытие при появлении", "Розмиття при появі", "Blur on appearing");
        add("Подъём снизу", "Підйом знизу", "Rise from below");
        add("Увеличение (пружина)", "Збільшення (пружина)", "Grow (spring)");
        add("Лёгкий поворот", "Легкий поворот", "Slight tilt");
        add("Анимация удаления", "Анімація видалення", "Deleting animation");
        add("Плавный курсор", "Плавний курсор", "Gliding cursor");
        add("Кривая", "Крива", "Curve");
        add("мягкая", "м'яка", "soft");
        add("пружина", "пружина", "spring");
        add("резкая", "різка", "sharp");
        add("выскок", "виска", "pop-out");
        add("Буквы выезжают и пружинят, удалённые улетают, курсор плывёт. В комментариях и сообщениях.", "Літери виїжджають і пружинять, видалені відлітають, курсор пливе. У коментарях і повідомленнях.", "Letters spring in, deleted ones fly away, the cursor glides. In comments and messages.");
        add("Скорость", "Швидкість", "Speed");
        add("быстро", "швидко", "fast");
        add("плавно", "плавно", "smooth");
        add("медленно", "повільно", "slow");
        add("СЕТКА", "СІТКА", "GRID");
        add("Выкл", "Вимк", "Off");
        add("Центр и линии от углов", "Центр і лінії від кутів", "Centre and lines from corners");
        add("Сдвиг идёт по линиям сетки", "Зсув іде по лініях сітки", "Moves go along the grid lines");
        add("Скрыть, сдвинуть, увеличить или перекрасить любой элемент TikTok", "Приховати, зсунути, збільшити чи перефарбувати будь-який елемент TikTok", "Hide, move, enlarge or recolour any part of TikTok");
        add("Буквы выпрыгивают, удалённые улетают, курсор плывёт", "Літери вистрибують, видалені відлітають, курсор пливе", "Letters pop in, deleted ones fly away, the cursor glides");
        add("Мои репосты", "Мої репости", "My reposts");
        add("Удалить все свои репосты разом", "Видалити всі свої репости разом", "Remove all your reposts at once");
        add("Удалить все мои репосты", "Видалити всі мої репости", "Remove all my reposts");
        add("Отменит каждый ваш репост, по одному", "Скасує кожен ваш репост, по одному", "Takes back every repost of yours, one by one");
        add("Личные сообщения", "Особисті повідомлення", "Direct messages");
        add("Папки чатов и полоса историй", "Папки чатів і смуга історій", "Chat folders and the stories strip");
        add("Что скрыть во «Входящих»", "Що приховати у «Вхідних»", "What to hide in the inbox");
        add("Без «в сети», «прочитано» и «печатает»", "Без «в мережі», «прочитано» і «друкує»", "No online, read or typing");
        add("Чаты, серии, уведомления", "Чати, серії, сповіщення", "Chats, streaks, notifications");
        add("Без ограничения TikTok на длину комментария.", "Без обмеження TikTok на довжину коментаря.", "Without TikTok's limit on a comment's length.");
        add("Редактор интерфейса", "Редактор інтерфейсу", "Interface editor");
        add("Открыть редактор", "Відкрити редактор", "Open the editor");
        add("Нажимайте на любой элемент TikTok: скрыть, сдвинуть, изменить размер и цвет", "Натискайте на будь-який елемент TikTok: приховати, зсунути, змінити розмір і колір", "Tap anything in TikTok: hide it, move it, resize or recolour it");
        add("Откройте нужный экран TikTok", "Відкрийте потрібний екран TikTok", "Open the TikTok screen you want");
        add("Сбросить все правки", "Скинути всі правки", "Reset every change");
        add("Папки в личных сообщениях", "Папки в особистих повідомленнях", "Folders in direct messages");
        add("Добавить чат в папку: долгое нажатие на чат, «Добавить в папку».", "Додати чат до папки: довге натискання на чат, «Додати до папки».", "To put a chat in a folder: long-press it, then “Add to folder”.");
        add("Автор LotusTok: призрак, папки, редактор интерфейса, анимация набора и другое", "Автор LotusTok: привид, папки, редактор інтерфейсу, анімація набору та інше", "Made LotusTok: the ghost, folders, the interface editor, the typing animation and more");
        add("Плагин для TikFlow: из него призрак и длинные комментарии", "Плагін для TikFlow: з нього привид і довгі коментарі", "A TikFlow plugin: the ghost and long comments come from it");
        add("Часть дизайна TikFlow", "Частина дизайну TikFlow", "Some of the TikFlow design");
        add("Задачи  ·  Свернуть",
                "Завдання  ·  Згорнути",
                "Tasks  ·  Collapse");
        add("Нет сетевых задач",
                "Немає мережевих завдань",
                "No network tasks");
        add("Загрузка",
                "Завантаження",
                "Downloading");
        add("Отменить",
                "Скасувати",
                "Cancel");
        add("Повторить",
                "Повторити",
                "Retry");
        add("Загрузка завершена",
                "Завантаження завершено",
                "Download finished");
        add("Лучшее",
                "Найкраще",
                "Best");
        add(" кбит/с",
                " кбіт/с",
                " kbit/s");
        add("Фото ",
                "Фото ",
                "Photo ");
        add("Отмена…",
                "Скасування…",
                "Cancelling…");
        add("Готово",
                "Готово",
                "Done");
        add("Без аккаунта",
                "Без акаунта",
                "No account");
        add("Аккаунт ",
                "Акаунт ",
                "Account ");
        add("Мод",
                "Мод",
                "Mod");
        add("Этот аккаунт",
                "Цей акаунт",
                "This account");
        add("Завершено",
                "Завершено",
                "Finished");
        add("Отменено",
                "Скасовано",
                "Cancelled");
        add("Ошибка",
                "Помилка",
                "Failed");
        add("Сохранять комментарии",
                "Зберігати коментарі",
                "Save comments");
        add("Сохранённые комментарии",
                "Збережені коментарі",
                "Saved comments");
        add("Своё значение",
                "Власне значення",
                "Custom value");
        add(" видео",
                " відео",
                " videos");
        add("Количество видео",
                "Кількість відео",
                "Number of videos");
        add("Отмена",
                "Скасувати",
                "Cancel");
        add("Выбрать",
                "Вибрати",
                "Choose");
        add("Введите число от 1 до 10000",
                "Введіть число від 1 до 10000",
                "Enter a number from 1 to 10000");
        add("Не удалось выбрать количество",
                "Не вдалося вибрати кількість",
                "Could not set the number");
        add("500 видео",
                "500 відео",
                "500 videos");
        add("1000 видео",
                "1000 відео",
                "1000 videos");
        add("Количество видео: 1–10000",
                "Кількість відео: 1–10000",
                "Number of videos: 1–10000");
        add("Не удалось сохранить комментарии. Повторите загрузку при подключении к интернету.",
                "Не вдалося зберегти коментарі. Повторіть завантаження, коли буде інтернет.",
                "Could not save the comments. Download again when you are online.");
        add("Количество комментариев: 1–1000",
                "Кількість коментарів: 1–1000",
                "Number of comments: 1–1000");
        add("Больше комментариев — дольше загрузка и больше места. Популярные в приоритете. Лайки сохраняются на момент загрузки. Применяется к следующим офлайн-загрузкам.",
                "Більше коментарів — довше завантаження і більше місця. Популярні мають пріоритет. Вподобання зберігаються на момент завантаження. Діє для наступних офлайн-завантажень.",
                "More comments take longer to download and more space. Popular ones come first. Likes are saved as they were when downloaded. Applies to the next offline downloads.");
        add("Комментарии офлайн",
                "Коментарі офлайн",
                "Offline comments");
        add("Сохранить",
                "Зберегти",
                "Save");
        add("Введите число от 1 до 1000",
                "Введіть число від 1 до 1000",
                "Enter a number from 1 to 1000");
        add("ОК",
                "ОК",
                "OK");
        add("Видео ",
                "Відео ",
                "Video ");
        add("Сохранённых комментариев пока нет. Включите сохранение перед загрузкой офлайн-видео.",
                "Збережених коментарів поки немає. Увімкніть збереження перед завантаженням офлайн-відео.",
                "No saved comments yet. Turn saving on before downloading videos for offline.");
        add("Закрыть",
                "Закрити",
                "Close");
        add("Очередь занята. Повторите чуть позже.",
                "Черга зайнята. Повторіть трохи пізніше.",
                "The queue is busy. Try again a little later.");
        add("Комментарии ещё загружаются.",
                "Коментарі ще завантажуються.",
                "The comments are still downloading.");
        add("Для этого видео комментарии не сохранены. Включите сохранение перед его офлайн-загрузкой.",
                "Для цього відео коментарі не збережено. Увімкніть збереження перед його офлайн-завантаженням.",
                "No comments were saved for this video. Turn saving on before downloading it for offline.");
        add("Сохранено: ",
                "Збережено: ",
                "Saved: ");
        add(" · лайки на момент загрузки",
                " · вподобання на момент завантаження",
                " · likes as of the download");
        add("У видео нет доступных комментариев.",
                "У відео немає доступних коментарів.",
                "This video has no comments available.");
        add("Поделиться ZIP",
                "Поділитися ZIP",
                "Share as ZIP");
        add("Не удалось прочитать архив комментариев.",
                "Не вдалося прочитати архів коментарів.",
                "Could not read the comment archive.");
        add("Архив комментариев",
                "Архів коментарів",
                "Comment archive");
        add("Не удалось открыть приложение для передачи ZIP.",
                "Не вдалося відкрити застосунок для передачі ZIP.",
                "Could not open an app to share the ZIP.");
        add("Пока пусто — нажмите +",
                "Поки порожньо — натисніть +",
                "Nothing yet — tap +");
        add("Название",
                "Назва",
                "Name");
        add("Версия",
                "Версія",
                "Version");
        add("Автор",
                "Автор",
                "Author");
        add("Кнопки",
                "Кнопки",
                "Buttons");
        add("Применить",
                "Застосувати",
                "Apply");
        add("Иконка",
                "Іконка",
                "Icon");
        add("Выбрать другую",
                "Вибрати іншу",
                "Choose another");
        add("Убрать",
                "Прибрати",
                "Remove");
        add("На устройстве нет выбора файлов",
                "На пристрої немає вибору файлів",
                "This device has no file picker");
        add("Название кнопки",
                "Назва кнопки",
                "Button label");
        add("Сообщение",
                "Повідомлення",
                "Message");
        add("Копировать",
                "Копіювати",
                "Copy");
        add("Окно",
                "Вікно",
                "Window");
        add("Текст",
                "Текст",
                "Text");
        add("Сохранено",
                "Збережено",
                "Saved");
        add("Не сохранено",
                "Не збережено",
                "Not saved");
        add("Проверьте поля",
                "Перевірте поля",
                "Check the fields");
        add("Не удалось прочитать иконку",
                "Не вдалося прочитати іконку",
                "Could not read the icon");
        add("Иконка слишком большая",
                "Іконка завелика",
                "The icon is too large");
        add("Файл больше ",
                "Файл більший за ",
                "The file is over ");
        add(" МБ",
                " МБ",
                " MB");
        add(" КБ",
                " КБ",
                " KB");
        add("Предпросмотр",
                "Попередній перегляд",
                "Preview");
        add("Выключить",
                "Вимкнути",
                "Switch off");
        add("Включить",
                "Увімкнути",
                "Switch on");
        add("Редактировать",
                "Редагувати",
                "Edit");
        add("Ещё",
                "Ще",
                "More");
        add("Отправить на проверку",
                "Надіслати на перевірку",
                "Send for review");
        add("Копировать исходник",
                "Копіювати вихідний код",
                "Copy the source");
        add("Удалить",
                "Видалити",
                "Delete");
        add("Скопировано",
                "Скопійовано",
                "Copied");
        add("Задачи",
                "Завдання",
                "Tasks");
        add("Сохранено в ",
                "Збережено в ",
                "Saved to ");
        add("Подсказки",
                "Підказки",
                "Hints");
        add("Обучение",
                "Навчання",
                "Tutorial");
        add("Глаз в ленте включает и выключает приглушение на лету.",
                "Око в стрічці вмикає й вимикає приглушення на льоту.",
                "The eye in the feed turns dimming on and off.");
        add("Тормозит приложение: подвисаний за этот запуск",
                "Гальмує застосунок: підвисань за цей запуск",
                "Slows the app down: stalled this run for");
        add("с", "с", "s");
        add("Включён",
                "Увімкнено",
                "On");
        add("Выключен",
                "Вимкнено",
                "Off");
        add("Время отправки",
                "Час надсилання",
                "Time to send");
        add("Отчёты о сбоях",
                "Звіти про збої",
                "Crash reports");
        add("Технический стек сбоя, без сообщений и аккаунта.",
                "Технічний стек збою, без повідомлень і акаунта.",
                "A technical crash trace, without messages or account.");
        add("Выше",
                "Вище",
                "Up");
        add("Ниже",
                "Нижче",
                "Down");
        add("Укажите цвет в формате #RRGGBB",
                "Вкажіть колір у форматі #RRGGBB",
                "Give the colour as #RRGGBB");
        add("Удерживайте для действий",
                "Утримуйте для дій",
                "Hold for actions");
        add("Назад",
                "Назад",
                "Back");
        add("Настройки",
                "Налаштування",
                "Settings");
        add("Включено",
                "Увімкнено",
                "On");
        add("Выключено",
                "Вимкнено",
                "Off");
        add("Включена",
                "Увімкнена",
                "On");
        add("Выключена",
                "Вимкнена",
                "Off");
        add("Реклама скрыта",
                "Рекламу приховано",
                "Ads hidden");
        add("Реклама разрешена",
                "Рекламу дозволено",
                "Ads allowed");
        add("Без водяного знака",
                "Без водяного знака",
                "No watermark");
        add("Обычное сохранение",
                "Звичайне збереження",
                "Ordinary saving");
        add("Откройте свой профиль",
                "Відкрийте свій профіль",
                "Open your profile");
        add("Открыть настройки",
                "Відкрити налаштування",
                "Open settings");
        add("Оформление",
                "Оформлення",
                "Appearance");
        add("Профиль",
                "Профіль",
                "Profile");
        add("Лента и видео",
                "Стрічка та відео",
                "Feed and video");
        add("Инструменты",
                "Інструменти",
                "Tools");
        add("О проекте",
                "Про проєкт",
                "About");
        add("Серии и уведомления",
                "Серії та сповіщення",
                "Streaks and notifications");
        add("Акцент меняет цвет кнопок и вкладок. Тема и шрифты отдельно.",
                "Акцент змінює колір кнопок і вкладок. Тема й шрифти окремо.",
                "The accent recolours buttons and tabs. Theme and fonts are separate.");
        add("Значки и градиент на ник. Сначала надо один раз подтвердить аккаунт.",
                "Значки й градієнт на нік. Спершу треба один раз підтвердити акаунт.",
                "Badges and a gradient name. Confirm the account once first.");
        add("Удержание «Отправить» открывает скачивание и перемотку, удержание края видео ускоряет его.",
                "Утримання «Надіслати» відкриває завантаження й перемотування, утримання краю відео пришвидшує його.",
                "Hold Share for downloading and seeking; hold the edge of a video to speed it up.");
        add("Скачивание, копии настроек, диагностика и журнал.",
                "Завантаження, копії налаштувань, діагностика й журнал.",
                "Downloads, settings backups, diagnostics and the diary.");
        add("Автопродление серий и уведомления мода.",
                "Автопродовження серій і сповіщення мода.",
                "Streaks kept going on their own, and the mod's notifications.");
        add("Понятно",
                "Зрозуміло",
                "Got it");
        add("Акцент, тема и шрифты",
                "Акцент, тема та шрифти",
                "Accent, theme and fonts");
        add("Значки, градиент и аккаунт",
                "Значки, градієнт і акаунт",
                "Badges, gradient and account");
        add("Просмотр, кнопки, защита экрана и регион",
                "Перегляд, кнопки, захист екрана та регіон",
                "Viewing, buttons, screen protection and region");
        add("Скачивание, копии и диагностика",
                "Завантаження, копії та діагностика",
                "Downloads, backups and diagnostics");
        add("Серии и уведомления",
                "Серії та сповіщення",
                "Streaks and notifications");
        add("Защита экрана",
                "Захист екрана",
                "Screen protection");
        add("Потяните вниз, чтобы закрыть",
                "Потягніть униз, щоб закрити",
                "Pull down to close");
        add("Серии",
                "Серії",
                "Streaks");
        add("При сером огоньке", "При сірому вогнику", "When flame is grey");
        add("В %02d:%02d",
                "О %02d:%02d",
                "At %02d:%02d");
        add("Время автопродления",
                "Час автопродовження",
                "Time to keep streaks alive");
        add("Отправка один раз в день после выбранного времени, пока открыт TikTok.",
                "Надсилання раз на день після вибраного часу, поки відкритий TikTok.",
                "Sends once a day after the chosen time while TikTok is open.");
        add("Без расписания",
                "Без розкладу",
                "No schedule");
        add("Активно", "Активно", "Active");
        add("Выключено", "Вимкнено", "Off");
        add("Нет", "Немає", "None");
        add("сер.", "сір.", "grey");
        add("Исключено: ", "Виключено: ", "Excluded: ");
        add("Нет подключения к сети", "Немає підключення до мережі", "No internet connection");
        add("Чат ещё не готов, попробуйте позже", "Чат ще не готовий, спробуйте пізніше", "Chat isn't ready yet, try again later");
        add(" с",
                " с",
                " s");
        add("Графити",
                "Графіті",
                "Graffiti");
        add("Блестящий",
                "Блискучий",
                "Shiny");
        add("Косплей на ТикТок",
                "Косплей на ТікТок",
                "TikTok cosplay");
        add("Глитч",
                "Глітч",
                "Glitch");
        add("Точечная",
                "Крапкова",
                "Dotted");
        add("Терминал",
                "Термінал",
                "Terminal");
        add("Гламурная",
                "Гламурна",
                "Glamour");
        add("Толстый тилкайо",
                "Товстий тілкайо",
                "Fat tilcayo");
        add("Вид профиля, аккаунт и репосты",
                "Вигляд профілю, акаунт і репости",
                "Profile look, account and reposts");
        add("Совместимость и информация о форке",
                "Сумісність та інформація про форк",
                "Compatibility and fork info");
        add("Чат …", "Чат …", "Chat …");
        add("Сегодня в ", "Сьогодні о ", "Today at ");
        add("в ", "о ", "at ");
        add("отправлено ", "надіслано ", "sent ");
        add(" из ", " з ", " of ");
        add("Активные серии", "Активні серії", "Active streaks");
        add("Только серые огоньки", "Лише сірі вогники", "Grey flames only");
        add("Случайный стикер", "Випадковий стікер", "Random sticker");
        add("Случайный • ", "Випадковий • ", "Random • ");
        add("Загрузка…", "Завантаження…", "Loading…");
        add("Не выбран", "Не вибрано", "Not selected");
        add("Выбран", "Вибрано", "Selected");
        add("Активных серий пока нет", "Активних серій поки немає", "No active streaks yet");
        add("Переключатели управляют автопродлением",
                "Перемикачі керують автопродовженням",
                "Switches control auto-renewal");
        add("🩶 ждёт", "🩶 чекає", "🩶 waiting");
        add("🔥 активен", "🔥 активний", "🔥 active");
        add("дн.", "дн.", "d.");
        add("✓ сегодня", "✓ сьогодні", "✓ today");
        add("Базовые функции: выбор региона, блокировка рекламы, чёрный список, перемотка и скорость, копирование комментариев, сохранение аватаров, защита экрана от выгорания, настройка темы и акцента.",
                "Базові функції: вибір регіону, блокування реклами, чорний список, перемотування й швидкість, копіювання коментарів, збереження аватарів, захист екрана від вигоряння, налаштування теми й акценту.",
                "Core features: region picker, ad blocking, blacklist, seek and speed controls, comment copying, avatar saving, burn-in screen protection, theme and accent customization.");
        add("Без «в сети», «прочитано», «печатает» и просмотров",
                "Без «у мережі», «прочитано», «друкує» і переглядів",
                "Hide online status, read receipts, typing indicator, and views");
        add("Без метки «кто поделился»", "Без мітки «хто поділився»", "Without the \"who shared\" tag");
        add("Блокировать фоновые WakeLock", "Блокувати фонові WakeLock", "Block background WakeLocks");
        add("Блокирует постоянный опрос датчиков движения через SensorManager.registerListener.\n\nПримерная экономия: ~2–4% заряда.",
                "Блокує постійне опитування датчиків руху через SensorManager.registerListener.\n\nПриблизна економія: ~2–4% заряду.",
                "Blocks continuous motion sensor polling via SensorManager.registerListener.\n\nEstimated savings: ~2–4% battery.");
        add("Быстрый режим", "Швидкий режим", "Quick mode");
        add("Версия TikTok", "Версія TikTok", "TikTok version");
        add("Версия, автор и информация о моде", "Версія, автор та інформація про мод", "Version, author, and mod info");
        add("Включает Cronet и локальный DNS-кэш, отключает нативное логирование запросов — модем быстрее завершает запросы и уходит в сон.\n\nПримерная экономия: ~2–4% заряда.",
                "Вмикає Cronet і локальний DNS-кеш, вимикає нативне логування запитів — модем швидше завершує запити і засинає.\n\nПриблизна економія: ~2–4% заряду.",
                "Enables Cronet and local DNS cache, disables native request logging so the modem finishes requests faster.\n\nEstimated savings: ~2–4% battery.");
        add("Включает все реальные оптимизации разом: аппаратный декодер, отключение ИИ Pitaya, GPU-апскейла BMF SR, пререндера, P2P, предзагрузки, телеметрии, датчиков, WakeLock и вибрации.\n\nПримерная экономия: ~15–25% заряда.",
                "Вмикає всі реальні оптимізації разом: апаратний декодер, вимкнення ШІ Pitaya, GPU-апскейлу BMF SR, пререндера, P2P, передзавантаження, телеметрії, датчиків, WakeLock та вібрації.\n\nПриблизна економія: ~15–25% заряду.",
                "Enables all real optimizations at once: hardware decoder, disabling Pitaya AI, BMF SR GPU upscale, pre-render, P2P, preloading, telemetry, sensors, WakeLocks, and haptics.\n\nEstimated savings: ~15–25% battery.");
        add("Включает нативный Data Saver: снижает битрейт видеопотока, уменьшая нагрузку на модем и видеодекодер.\n\nПримерная экономия: ~3–6% заряда.",
                "Вмикає нативний Data Saver: знижує бітрейт відеопотоку, зменшуючи навантаження на модем і відеодекодер.\n\nПриблизна економія: ~3–6% заряду.",
                "Enables native Data Saver: lowers video bitrate, reducing modem and video decoder load.\n\nEstimated savings: ~3–6% battery.");
        add("Включает прямой аппаратный оверлей SurfaceView без лишнего копирования текстур.\n\nПримерная экономия: ~3–6% заряда.",
                "Вмикає прямий апаратний оверлей SurfaceView без зайвого копіювання текстур.\n\nПриблизна економія: ~3–6% заряда.",
                "Enables direct SurfaceView hardware overlay without extra texture copies.\n\nEstimated savings: ~3–6% battery.");
        add("Воспроизведение, GPU и CPU", "Відтворення, GPU та CPU", "Playback, GPU, and CPU");
        add("Вт", "Вт", "W");
        add("Глушит вызовы вибромотора Vibrator.vibrate и тактильный отклик интерфейса по всему приложению.\n\nПримерная экономия: ~1–2% заряда.",
                "Глушить виклики вібромотора Vibrator.vibrate та тактильний відгук інтерфейсу по всьому додатку.\n\nПриблизна економія: ~1–2% заряду.",
                "Mutes Vibrator.vibrate calls and UI haptic feedback app-wide.\n\nEstimated savings: ~1–2% battery.");
        add("Датчики, WakeLock и отклик", "Датчики, WakeLock та відгук", "Sensors, WakeLocks, and haptics");
        add("День", "День", "Day");
        add("Если включено, при вылете сохраняет причину краша в папку Загрузки/TikFlow и показывает уведомление.",
                "Якщо ввімкнено, під час вильоту зберігає причину крашу в папку Завантаження/TikFlow і показує сповіщення.",
                "When enabled, saves crash details to Downloads/TikFlow and shows a notification.");
        add("Замер сброшен", "Вимір скинуто", "Measurement reset");
        add("Запретить программный кодек ByteVC2", "Заборонити програмний кодек ByteVC2", "Disable software ByteVC2 codec");
        add("Запрещает TikTok использовать ваш телефон как P2P-узел для фоновой раздачи видеофрагментов другим пользователям.\n\nПримерная экономия: ~3–7% заряда + экономия трафика.",
                "Забороняє TikTok використовувати ваш телефон як P2P-вузол для фонової роздачі відеофрагментів іншим користувачам.\n\nПриблизна економія: ~3–7% заряду + економія трафіку.",
                "Prevents TikTok from using your phone as a P2P node to seed video chunks in the background.\n\nEstimated savings: ~3–7% battery + data saved.");
        add("Запрещает плееру поднимать второй фоновый декодер и заранее декодировать кадры следующего ролика.\n\nПримерная экономия: ~3–6% заряда.",
                "Забороняє плеєру піднімати другий фоновий декодер і заздалегідь декодувати кадри наступного ролика.\n\nПриблизна економія: ~3–6% заряду.",
                "Stops the player from spinning up a second background decoder to pre-decode the next video.\n\nEstimated savings: ~3–6% battery.");
        add("Идёт запись… Нажмите здесь или на плавающую кнопку «Стоп» для сохранения в Загрузки/TikFlow.",
                "Триває запис… Натисніть тут або на плаваючу кнопку «Стоп» для збереження в Завантаження/TikFlow.",
                "Recording… Tap here or the floating Stop button to save to Downloads/TikFlow.");
        add("Краш-репорт", "Краш-репорт", "Crash report");
        add("Лента, профиль, чаты и видео", "Стрічка, профіль, чати та відео", "Feed, profile, chats, and video");
        add("МБ", "МБ", "MB");
        add("Максимальное энергосбережение", "Максимальне енергозбереження", "Maximum power saving");
        add("Мощное логирование всего приложения, всех модулей, памяти, потоков и утечек. После старта появится плавающая кнопка «Стоп».",
                "Потужне логування всього додатка, усіх модулів, пам'яті, потоків та витоків. Після старту з'явиться плаваюча кнопка «Стоп».",
                "Deep logging of all modules, memory, threads, and leaks. A floating Stop button will appear after starting.");
        add("На зарядке", "На зарядці", "Charging");
        add("Настройки оптимизации", "Налаштування оптимізації", "Optimization settings");
        add("Не даёт TikTok удерживать процессор в активном состоянии через PowerManager.WakeLock.acquire.\n\nПримерная экономия: ~2–5% заряда в простое.",
                "Не дає TikTok утримувати процесор в активному стані через PowerManager.WakeLock.acquire.\n\nПриблизна економія: ~2–5% заряду в простої.",
                "Stops TikTok from keeping the CPU awake via PowerManager.WakeLock.acquire.\n\nEstimated savings: ~2–5% idle battery.");
        add("Неделя", "Тиждень", "Week");
        add("О TikFlow", "Про TikFlow", "About TikFlow");
        add("О моде", "Про мод", "About mod");
        add("Оптимизация", "Оптимізація", "Optimization");
        add("Оптимизация GPU и SurfaceView", "Оптимізація GPU та SurfaceView", "GPU and SurfaceView optimization");
        add("Останавливает фоновый запуск локальных ML-моделей Pitaya / ByteNN на CPU и NPU.\n\nПримерная экономия: ~4–8% заряда.",
                "Зупиняє фоновий запуск локальних ML-моделей Pitaya / ByteNN на CPU та NPU.\n\nПриблизна економія: ~4–8% заряду.",
                "Stops background Pitaya / ByteNN local ML models on CPU and NPU.\n\nEstimated savings: ~4–8% battery.");
        add("Отключает декоративные Lottie-анимации в ленте (лайк остаётся рабочим) и размытие MotionBlur.\n\nПримерная экономия: ~1–3% заряда.",
                "Вимикає декоративні Lottie-анімації у стрічці (лайк залишається робочим) і розмиття MotionBlur.\n\nПриблизна економія: ~1–3% заряду.",
                "Disables decorative feed Lottie animations (like stays active) and MotionBlur.\n\nEstimated savings: ~1–3% battery.");
        add("Отключает нейросетевой апскейл и цветокоррекцию BMF Hydra, которые гоняют шейдеры на GPU для каждого кадра видео.\n\nПримерная экономия: ~5–10% заряда.",
                "Вимикає нейромережевий апскейл і корекцію кольору BMF Hydra, які ганяють шейдери на GPU для кожного кадру відео.\n\nПриблизна економія: ~5–10% заряду.",
                "Disables BMF Hydra neural upscaling and color shaders on GPU per frame.\n\nEstimated savings: ~5–10% battery.");
        add("Отключает программное декодирование тяжёлого кодека ByteVC2 (VVC) и софт-фолбэк ByteVC1, снижая нагрев и нагрузку на CPU.\n\nПримерная экономия: ~4–9% заряда.",
                "Вимикає програмне декодування важкого кодека ByteVC2 (VVC) і софт-фолбек ByteVC1, знижуючи нагрів і навантаження на CPU.\n\nПриблизна економія: ~4–9% заряду.",
                "Disables software decoding of heavy ByteVC2 (VVC) and ByteVC1 fallback, lowering heat and CPU load.\n\nEstimated savings: ~4–9% battery.");
        add("Отключает фоновое скачивание следующих роликов, субтитров, TTS и ресурсов GeckoX впрок (особенно полезно при чтении комментариев и паузах).\n\nПримерная экономия: ~3–8% заряда.",
                "Вимикає фонове завантаження наступних роликів, субтитрів, TTS і ресурсів GeckoX наперед (особливо корисно під час читання коментарів і пауз).\n\nПриблизна економія: ~3–8% заряду.",
                "Disables background prefetching of next videos, captions, TTS, and GeckoX assets.\n\nEstimated savings: ~3–8% battery.");
        add("Отключает фоновый сбор и отправку метрик производительности APM, Slardar, AppLog и логов плеера.\n\nПримерная экономия: ~2–4% заряда.",
                "Вимикає фоновий збір та відправлення метрик продуктивності APM, Slardar, AppLog і логів плеєра.\n\nПриблизна економія: ~2–4% заряду.",
                "Disables background collection and upload of APM, Slardar, AppLog, and player logs.\n\nEstimated savings: ~2–4% battery.");
        add("Отключено 121 фоновый сервис, трекер и виджет (телеметрия, KeepAlive, KeepWarm, AppsFlyer, Cast, Live/Shop/PIPO).",
                "Вимкнено 121 фоновий сервіс, трекер і віджет (телеметрія, KeepAlive, KeepWarm, AppsFlyer, Cast, Live/Shop/PIPO).",
                "Disabled 121 background services, trackers, and widgets (telemetry, KeepAlive, KeepWarm, AppsFlyer, Cast, Live/Shop/PIPO).");
        add("Отключить GPU-апскейл видео (BMF SR)", "Вимкнути GPU-апскейл відео (BMF SR)", "Disable GPU video upscaling (BMF SR)");
        add("Отключить P2P-раздачу (AVMDL)", "Вимкнути P2P-роздачу (AVMDL)", "Disable P2P seeding (AVMDL)");
        add("Отключить ИИ-движок (Pitaya / ML)", "Вимкнути ШІ-рушій (Pitaya / ML)", "Disable AI engine (Pitaya / ML)");
        add("Отключить вибрацию и отклик", "Вимкнути вібрацію та відгук", "Disable vibration and haptics");
        add("Отключить датчики (гироскоп / акселерометр)", "Вимкнути датчики (гіроскоп / акселерометр)", "Disable sensors (gyroscope / accelerometer)");
        add("Отключить лишние анимации и размытие", "Вимкнути зайві анімації та розмиття", "Disable extra animations and blur");
        add("Отключить предзагрузку видео и Gecko", "Вимкнути передзавантаження відео та Gecko", "Disable video and Gecko preloading");
        add("Отключить пререндер следующего видео", "Вимкнути пререндер наступного відео", "Disable next-video pre-render");
        add("Отключить телеметрию (APM / Slardar)", "Вимкнути телеметрію (APM / Slardar)", "Disable telemetry (APM / Slardar)");
        add("Переиспользование кодека и CPU-оптимизация", "Повторне використання кодека та CPU-оптимізація", "Codec reuse and CPU optimization");
        add("Переиспользует MediaCodec и сессии плеера между свайпами вместо пересоздания, включает ускорение файлового I/O.\n\nПримерная экономия: ~2–5% заряда + плавнее свайпы.",
                "Повторно використовує MediaCodec і сесії плеєра між свайпами замість перестворення, вмикає прискорення файлового I/O.\n\nПриблизна економія: ~2–5% заряду + плавніші свайпи.",
                "Reuses MediaCodec and player sessions across swipes and enables file I/O optimizations.\n\nEstimated savings: ~2–5% battery + smoother swipes.");
        add("Подробнее о моде", "Детальніше про мод", "More about the mod");
        add("Полностью удалены магазин (TikTok Shop), эфиры (Live), платёжные модули, виджеты и лишние пункты настроек.",
                "Повністю видалені магазин (TikTok Shop), ефіри (Live), платіжні модулі, віджети та зайві пункти налаштувань.",
                "Completely removed TikTok Shop, Live streams, payment modules, widgets, and clutter settings.");
        add("Полный лог - Старт", "Повний лог - Старт", "Full log - Start");
        add("Полный лог - Стоп", "Повний лог - Стоп", "Full log - Stop");
        add("Чёрно-белый плюсик", "Чорно-білий плюсик", "Monochrome plus button");
        add("Делает кнопку «+» в нижней панели чёрно-белой", "Робить кнопку «+» у нижній панелі чорно-білою", "Makes the '+' button in the bottom bar black and white");
        add("Крупный", "Великий", "Large");
        add("Быстрый", "Швидкий", "Fast");
        add("Настраиваемый", "Налаштовуваний", "Custom");
        add("Количество частиц", "Кількість частинок", "Particle count");
        add("Размер снежинок", "Розмір сніжинок", "Snowflake size");
        add("Скорость", "Швидкість", "Speed");
        add("Направление", "Напрямок", "Direction");
        add("Влево", "Вліво", "Left");
        add("Вниз", "Вниз", "Down");
        add("Вправо", "Вправо", "Right");
        add("Качание из стороны в сторону", "Погойдування з боку в бік", "Side-to-side sway");
        add("Время жизни частицы", "Час життя частинки", "Particle lifetime");
        add(" с", " с", " s");
        add("Иконка в ленте включает и выключает приглушение на лету.", "Іконка у стрічці вмикає та вимикає приглушення на льоту.", "The icon in the feed toggles dimming on the fly.");
        add("Расширенный тактильный отклик", "Розширений тактильний відгук", "Extended tactile feedback");
        add("Добавляет мягкие тактильные эффекты при нажатии кнопок, переключении вкладок, свайпе видео, движении ползунков и открытии меню.",
                "Додає м'які тактильні ефекти при натисканні кнопок, перемиканні вкладок, свайпі відео, русі повзунків і відкритті меню.",
                "Adds subtle tactile effects for button presses, tab switches, video swipes, sliders, and opening sheets.");
        add("Проверить отклик: Свайп", "Перевірити відгук: Свайп", "Test feedback: Swipe");
        add("Мягкий магнитный импульс при смене видео", "М'який магнітний імпульс при зміні відео", "Soft magnetic detent on video swipe");
        add("Принудительно использует аппаратный видеодекодер (ASIC) вместо программного декодирования FFmpeg на ядрах CPU.\n\nПримерная экономия: ~5–10% заряда.",
                "Примусово використовує апаратний відеодекодер (ASIC) замість програмного декодування FFmpeg на ядрах CPU.\n\nПриблизна економія: ~5–10% заряду.",
                "Forces hardware video decoder (ASIC) instead of software FFmpeg decoding on CPU cores.\n\nEstimated savings: ~5–10% battery.");
        add("Размытие в движении", "Розмиття в русі", "Motion blur");
        add("Сбросить", "Скинути", "Reset");
        add("Сеть, P2P и фоновые модули", "Мережа, P2P та фонові модулі", "Network, P2P, and background modules");
        add("Скрыть Live-эфиры в ленте", "Приховати Live-ефіри у стрічці", "Hide Live streams in feed");
        add("Ток", "Струм", "Current");
        add("Только аппаратный декодер (HW)", "Тільки апаратний декодер (HW)", "Hardware decoder only (HW)");
        add("Трафик", "Трафік", "Traffic");
        add("Убирает прямые трансляции из ленты до запуска тяжёлого Live-декодера и WebSocket-чата.\n\nПримерная экономия: ~2–5% заряда.",
                "Прибирає прямі трансляції зі стрічки до запуску важкого Live-декодера та WebSocket-чату.\n\nПриблизна економія: ~2–5% заряду.",
                "Removes Live streams from the feed before the heavy Live decoder and WebSocket chat start.\n\nEstimated savings: ~2–5% battery.");
        add("Удалено 19 лишних нативных .so библиотек, сканер карт Microblink и 195 неиспользуемых языковых пакетов.",
                "Видалено 19 зайвих нативних .so бібліотек, сканер карток Microblink та 195 невикористовуваних мовних пакетів.",
                "Removed 19 unused native .so libraries, Microblink card scanner, and 195 unused locale packs.");
        add("Удалить все свои репосты", "Видалити всі свої репости", "Remove all your reposts");
        add("Улучшенная система «Видео офлайн»: теперь можно скачивать больше 200 видео за раз, автозагрузка комментариев к скачанным видео.",
                "Покращена система «Відео офлайн»: тепер можна завантажувати понад 200 відео за раз, автозавантаження коментарів до завантажених відео.",
                "Improved Offline Video: batch download 200+ videos at once with automatic comment caching.");
        add("Улучшенная система оптимизации и контроль расхода батареи.",
                "Покращена система оптимізації та контроль витрати батареї.",
                "Improved optimization engine and battery consumption monitoring.");
        add("Ускорение сети (Cronet + DNS-кэш)", "Прискорення мережі (Cronet + DNS-кеш)", "Network acceleration (Cronet + DNS cache)");
        add("Что вырезано", "Що вирізано", "What was removed");
        add("Что нового", "Що нового", "What's new");
        add("Экономия трафика и битрейта", "Економія трафіку та бітрейту", "Data and bitrate saver");
        add("Экран", "Екран", "Screen");
        add("Энергопотребление", "Енергоспоживання", "Power usage");
        add("батареи", "батареї", "battery");
        add("мА", "мА", "mA");
        add("мАч", "мАг", "mAh");
    }
}