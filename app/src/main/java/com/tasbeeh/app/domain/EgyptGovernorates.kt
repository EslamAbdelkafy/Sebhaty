package com.tasbeeh.app.domain

data class Governorate(
    val name: String,
    val latitude: Double,
    val longitude: Double
)

object EgyptGovernorates {
    val all: List<Governorate> = listOf(
        Governorate("القاهرة", 30.0444, 31.2357),
        Governorate("الجيزة", 30.0131, 31.2089),
        Governorate("الإسكندرية", 31.2001, 29.9187),
        Governorate("القليوبية", 30.4590, 31.1786),
        Governorate("الدقهلية", 31.0409, 31.3785),
        Governorate("الشرقية", 30.5877, 31.5020),
        Governorate("الغربية", 30.7865, 31.0004),
        Governorate("المنوفية", 30.5526, 31.0101),
        Governorate("البحيرة", 31.0341, 30.4682),
        Governorate("كفر الشيخ", 31.1107, 30.9388),
        Governorate("دمياط", 31.4175, 31.8144),
        Governorate("بورسعيد", 31.2653, 32.3019),
        Governorate("الإسماعيلية", 30.5965, 32.2715),
        Governorate("السويس", 29.9668, 32.5498),
        Governorate("الفيوم", 29.3084, 30.8428),
        Governorate("بني سويف", 29.0661, 31.0994),
        Governorate("المنيا", 28.0871, 30.7618),
        Governorate("أسيوط", 27.1783, 31.1859),
        Governorate("سوهاج", 26.5591, 31.6957),
        Governorate("قنا", 26.1551, 32.7160),
        Governorate("الأقصر", 25.6872, 32.6396),
        Governorate("أسوان", 24.0889, 32.8998),
        Governorate("البحر الأحمر", 27.2579, 33.8116),
        Governorate("الوادي الجديد", 25.4390, 30.5586),
        Governorate("مطروح", 31.3543, 27.2373),
        Governorate("شمال سيناء", 31.1321, 33.8033),
        Governorate("جنوب سيناء", 28.2364, 33.6254)
    )

    val defaultGovernorate: Governorate = all.first()
}
