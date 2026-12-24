import java.util.Properties

plugins {
    `java-library`
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

fun resolveAndroidJar(): java.io.File {
    val sdkFromEnv = System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT")
    val sdkFromProps = rootProject.file("local.properties").takeIf { it.isFile }?.let { f ->
        Properties().apply { f.inputStream().use(::load) }.getProperty("sdk.dir")
    }
    val sdkDir = listOfNotNull(
        sdkFromEnv,
        sdkFromProps,
        "${System.getProperty("user.home")}/Android/Sdk",
    ).map { file(it) }.firstOrNull { it.isDirectory }
        ?: error("Android SDK not found. Set ANDROID_HOME or sdk.dir in local.properties.")

    return sdkDir.resolve("platforms").listFiles()
        ?.mapNotNull { dir ->
            val api = dir.name.removePrefix("android-").substringBefore('.').toIntOrNull()
            val minor = dir.name.removePrefix("android-").substringAfter('.', "0").toIntOrNull() ?: 0
            val jar = dir.resolve("android.jar")
            if (api != null && jar.isFile) Triple(api, minor, jar) else null
        }
        ?.maxWithOrNull(compareBy({ it.first }, { it.second }))
        ?.third
        ?: error("No platforms/android-*/android.jar found under $sdkDir.")
}

dependencies {
    compileOnly(files(resolveAndroidJar()))
}
