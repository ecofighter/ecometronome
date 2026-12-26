plugins {
    alias(libs.plugins.android.application) apply false
    // AGP 9 はKotlinを内蔵している。ここでの宣言は内蔵Kotlinのバージョンを上げるためだけのもの。
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
