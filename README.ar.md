<p align="center"><img src="docs/assets/webly.svg" width="260" alt="Webly"></p>

<div dir="rtl">

حوّل موقعاً إلى تطبيق أندرويد قابل للتثبيت مباشرة من هاتفك.

<p><strong><a href="https://github.com/koodo-dev/Webly/releases/latest">تحميل Webly لأندرويد</a></strong> · <a href="README.md">English</a></p>

يتيح Webly لأصحاب المواقع ومستخدمي أندرويد تحويل المواقع إلى تطبيقات مستقلة بأيقونة وإعدادات خاصة بها. أدخل الدومين وخصّص التطبيق ثم أنشئ ملف APK مباشرة على جهازك.

<h2>المميزات</h2>

<ul>
<li>إنشاء ملفات APK مستقلة وحفظها وتثبيتها وتحديثها على الجهاز.</li>
<li>قوالب للبداية السريعة وتخصيص الأيقونة والألوان والتنقل والنطاقات والأذونات.</li>
<li>تبويب لتسجيل الدخول في التطبيقات المنشأة، يستخدم جلسة المتصفح لمتابعة تصفّح الموقع بعد تسجيل الدخول.</li>
<li>تصنيفات وبحث وترتيب وسجل نشاط مع مشاركة إعدادات المواقع واستيرادها وفحص توفرها.</li>
<li>حماية Webly والمواقع برمز PIN مع خيار المصادقة الحيوية.</li>
<li>نسخ احتياطي للمواقع والأيقونات ومفتاح توقيع التطبيقات المنشأة واستعادتها. احفظ ملفات النسخ الاحتياطي في مكان خاص.</li>
<li>واجهة عربية من اليمين إلى اليسار وواجهة إنجليزية مع وضع فاتح وداكن وتلقائي.</li>
</ul>

<h2>التثبيت على أندرويد</h2>

<ol>
<li>افتح <a href="https://github.com/koodo-dev/Webly/releases/latest">صفحة أحدث إصدار</a> وحمّل ملف <code>Webly-vX.Y.Z.apk</code>.</li>
<li>افتح الملف على أندرويد 8.0 أو أحدث.</li>
<li>إذا منع أندرويد التثبيت، افتح <strong>الإعدادات</strong> من التنبيه وفعّل <strong>السماح من هذا المصدر</strong> للمتصفح أو مدير الملفات الذي فتح الملف.</li>
<li>ارجع إلى المثبّت واضغط <strong>تثبيت</strong>. يمكنك إيقاف الإذن بعد ذلك.</li>
<li>قد يطلب أندرويد تفعيل الإذن لـ Webly عند تثبيت تطبيق أنشأته داخله.</li>
</ol>

<h2>لقطات الشاشة</h2>

<!-- screenshots -->
<table>
  <tr><th>الرئيسية وشبكة المواقع</th><th>إضافة موقع</th></tr>
  <tr>
    <td><img src="docs/screenshots/dashboard.png" width="245" alt="الرئيسية وشبكة المواقع"></td>
    <td><img src="docs/screenshots/editor.png" width="245" alt="إضافة موقع"></td>
  </tr>
</table>
<table>
  <tr><th>الرئيسية بالعربية والوضع الداكن</th><th>خيارات الأيقونة بالعربية</th></tr>
  <tr>
    <td><img src="docs/screenshots/dashboard-ar-dark.png" width="245" alt="الرئيسية بالعربية والوضع الداكن"></td>
    <td><img src="docs/screenshots/icon-options-ar.png" width="245" alt="خيارات الأيقونة بالعربية"></td>
  </tr>
</table>
<table>
  <tr><th>إعدادات المظهر واللغة</th><th>سجل النشاط</th></tr>
  <tr>
    <td><img src="docs/screenshots/settings.png" width="245" alt="إعدادات المظهر واللغة"></td>
    <td><img src="docs/screenshots/activity.png" width="245" alt="سجل النشاط"></td>
  </tr>
</table>
<table>
  <tr><th>الإعدادات بالعربية عند تكبير الخط إلى 130%</th><th>محرّر المواقع بالعربية عند تكبير الخط إلى 130%</th></tr>
  <tr>
    <td><img src="docs/screenshots/settings-ar-large-text.png" width="245" alt="الإعدادات بالعربية عند تكبير الخط إلى 130%"></td>
    <td><img src="docs/screenshots/editor-ar-large-text.png" width="245" alt="محرّر المواقع بالعربية عند تكبير الخط إلى 130%"></td>
  </tr>
</table>
<!-- end screenshots -->

<h2>البناء من المصدر</h2>

<p>ثبّت JDK 17 وAndroid SDK مع <code>platforms;android-37.0</code> و<code>build-tools;37.0.0</code> و<code>platform-tools</code>، ثم نفّذ أمر البناء.</p>

<pre dir="ltr"><code>./gradlew testDebugUnitTest :app:assembleDebug</code></pre>

<p>ستجد نسخة التطوير في <code>app/build/outputs/apk/debug/app-debug.apk</code>. راجع <a href="docs/RELEASING.md">دليل الإصدار</a> لنشر النسخ الموقّعة.</p>

<h2>by Koodo</h2>

<p>طوّرت Koodo تطبيق Webly وأتاحته بموجب <a href="LICENSE">ترخيص MIT</a>. يتوفر خطا <a href="fonts/Cairo-OFL.txt">القاهرة</a> و<a href="fonts/Tajawal-OFL.txt">Tajawal</a> بموجب ترخيص SIL Open Font، وتتوفر <a href="licenses/Material-Icons.txt">أيقونات Material</a> بموجب Apache 2.0.</p>

</div>
