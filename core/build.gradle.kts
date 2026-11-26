plugins {
    alias(libs.plugins.lime.android.library.compose)
    alias(libs.plugins.lime.android.hilt)
}

android {
    namespace = "xyz.larkzhh.lime.core"
    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    // 原 core:domain / core:navigation 对外暴露的 api
    api(libs.androidx.paging.common)
    api(libs.kotlinx.coroutines.core)
    api(libs.androidx.navigation.compose)
    api(libs.swipe.back)

    // Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.hilt.navigation.compose)

    // 基础工具
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.collection)
    implementation(libs.androidx.exifinterface)
    implementation(libs.kotlinx.coroutines.play.services)

    // 图片 / 动画 / Markdown
    implementation(libs.coil.compose)
    implementation(libs.lottie.compose)
    implementation(libs.telephoto.zoomable.image.coil3)
    implementation(libs.markdown.renderer.m3)
    implementation(libs.markdown.renderer.coil3)

    // 分页 / Room
    implementation(libs.androidx.paging.compose)
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.room.paging)

    // 网络
    implementation(libs.retrofit2)
    implementation(libs.retrofit2.converter.gson)
    implementation(libs.okhttp3)
    implementation(libs.okhttp3.logging.interceptor)
    implementation(libs.okio)
    implementation(libs.gson)

    // 存储 / 工具
    implementation(libs.mmkv)
    implementation(libs.zxing.core)
    implementation(libs.toasty)

    // 媒体 / 翻译 / 语音 / IM
    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.mlkit.translate)
    implementation(libs.vosk.android)
    implementation(libs.tencent.imsdk.plus)

    // 后台任务 / 桌面角标
    implementation(libs.androidx.work.runtime)
    implementation(libs.shortcut.badger)

    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
