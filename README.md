# LUMO Studio

محرّر Android لتحريك شخصيات ثلاثية الأبعاد انطلاقاً من تسجيل صوتي. الهدف هو درس قصير يقدر المبدع يراجع فيه النطق، يوجّه الأداء ويُخرج الشخصية منفصلة عن خلفية المعاينة للمونتاج.

**الإصدار المرجعي**　[2.0 للتجربة الخاصة](https://github.com/salbatro-p/Lumo-Studio/commit/2a0a58367942ffec7d1272d9dd6d823496b0fdad)　·　**المرحلة التالية**　[2.1 · الثبات وحماية المشروع](https://github.com/salbatro-p/Lumo-Studio/issues/1)

[أين وصلنا؟](STATUS.md)　·　[خطة العمل](docs/ROADMAP.md)　·　[سجل الجلسات](docs/sessions)　·　[دليل الاستخدام](Lumo2/README.md)　·　[البناء والاختبارات](CONTRIBUTING.md)

<p align="center">
  <img src="Lumo2/test/evidence/people.png" width="22%" alt="اختيار LUMO أو Snow">
  <img src="Lumo2/test/evidence/portrait.png" width="22%" alt="معاينة Snow بكامل الجسم">
  <img src="Lumo2/test/evidence/switched.png" width="22%" alt="LUMO في نفس المشهد">
  <img src="Lumo2/test/evidence/exporting.png" width="22%" alt="اختيار نوع التصدير">
</p>

لقطات من محاكي Android 9 للنسخة 2.0. شخصية Snow من [Blender Studio](https://studio.blender.org/characters/snow/) مع تكييف للهاتف، بموجب [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).

## ما يمكن تجربته اليوم

- افتح درس Burak أو تسجيلاً لقارئ واحد بلا موسيقى من 0.2 إلى 90 ثانية. التحليل محلي، ويمكن إضافة توقيت الكلمات.
- بدّل بين LUMO وSnow وراجع مواضع الإغلاق والحركات والكادر. فنسخة المعاينة، من **مشاريعي** تقدر تحفظ أكثر من حلقة، تسمّيها وترجع لآخر موضع فيها. فالإصدار المرجعي 2.0 فتح تسجيل جديد كيعوّض المشروع الوحيد.
- [قواعد الأوامر](Lumo2/LUMO-AI.txt) و[مثال JSON](Lumo2/example.json) كيسمحوا لمساعد نصّي يوجّه المشهد. الربط المباشر عبر MCP مخطط في [LM-049](docs/ROADMAP.md#lm-049).
- صدّر GLB متحركاً، حزمة GLB مع WAV، إطارات شفافة أو MP4 للكروما. راجع [حدود التصدير والاختبارات](Lumo2/QA.md) قبل المشاهد الطويلة.

## العمل الجاري

في [معاينة 2.1 الخاصة](docs/quality/STUDIO-21.md) يمكنك مراجعة مقاطع قصيرة من الشفاه، وقفل التصحيحات، وفحص الكادر وإصلاحه قبل التصدير. يعيد التطبيق فتح الملف المحفوظ ويتحقق منه قبل عرض المشاركة. تتيح بطاقة القدرات نسخ توجيهات للمساعد دون إرفاق التسجيل. إدراج النص اختياري لكل نسخة.

تخضع [مكتبة الحلقات](docs/quality/LM-002.md) وأدوات LM-003 إلى LM-007 للمراجعة. [LM-001 · ثبات التشغيل وأزرار المعاينة](docs/quality/LM-001.md) قيد التنفيذ. [سجل الهاتف](docs/quality/DEVICE.md) يفصل الاختبار على Samsung عن جولات المحاكي. يبقى 2.0 الإصدار المرجعي حتى استيفاء شروط المرحلة.

## برنامج التطوير

| المرحلة | محور العمل | عدد البنود | تتبّع GitHub |
|---|---|---:|---|
| 2.1 | الثبات وإعادة التشغيل وحماية التعديلات | 7 | [#1](https://github.com/salbatro-p/Lumo-Studio/issues/1) |
| 2.5 | النطق بالعربية والإنجليزية والتركية والفرنسية والإسبانية | 12 | [#2](https://github.com/salbatro-p/Lumo-Studio/issues/2) |
| 3.0 | توقيت النظر والإشارة والإخراج بالكلمات | 12 | [#3](https://github.com/salbatro-p/Lumo-Studio/issues/3) |
| 3.5 | الدروس والحوار والترجمة وطبقات المونتاج | 13 | [#4](https://github.com/salbatro-p/Lumo-Studio/issues/4) |
| 4.0 | أدوات المساعدين وربط Blender والإنتاج | 10 | [#5](https://github.com/salbatro-p/Lumo-Studio/issues/5) |
| 5.0 | شخصيات جديدة ونقل الحركة والتصيير | 10 | [#6](https://github.com/salbatro-p/Lumo-Studio/issues/6) |

[الخطة التفاعلية الأصلية](docs/planning/original/LUMO-Ideas-AR.html) تُحمّل ثم تُفتح محلياً في المتصفح للاستماع إلى التجربة. تابع التنفيذ من [النسخة المحدّثة للخطة](docs/ROADMAP.md).

## للمطورين والمساعدين

ابدأ من [تعليمات المتابعة](AGENTS.md) و[الحالة الحالية](STATUS.md). كل جلسة كتخلّي ملخّصاً للمشروع وخطوة واضحة للجلسة المقبلة.

| المرجع | أين تجده |
|---|---|
| مصدر Android، النماذج، محرك التحريك واختباراته | [Lumo2](Lumo2) · [خريطة الكود](docs/ARCHITECTURE.md) |
| طريقة التطوير ومعايير القبول | [CONTRIBUTING.md](CONTRIBUTING.md) · [القرارات](docs/decisions) |
| أدلة الجودة | [فحص الاستيراد](docs/quality/BASELINE.md) · [الهاتف](docs/quality/DEVICE.md) · [اللغات](docs/quality/SPEECH.md) |
| التغييرات حسب الإصدار | [CHANGELOG.md](CHANGELOG.md) |

المستودع خاص. ملفات البناء والتوقيع المحلية خارج Git. راجع [الأصول والتوزيع](docs/ASSETS.md) قبل مشاركة أي إصدار خارج التجربة الخاصة.
