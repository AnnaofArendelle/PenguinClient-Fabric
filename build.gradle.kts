import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

plugins {
    kotlin("jvm") version "2.4.10"
    id("fabric-loom") version "1.18.0-alpha.16"
    id("maven-publish")
}

version = "1.1.0-26.2"
group = "com.huhobot"

base {
    archivesName.set("penguin-server-fabric")
}

repositories {
    mavenCentral()
    maven("https://maven.fabricmc.net/")
}

// Minecraft 26.x 起原版不再混淆，Yarn / 官方映射均已停止发布，但 Loom 仍要求
// mappings 配置非空。这里生成一个三命名空间的空 tiny v2 存根，
// 使 remapJar / remapSourcesJar 成为恒等变换。
//
// 注意：Loom 在**配置阶段**就要解析 mappings 依赖，所以存根必须在此刻已存在，
// 无法改写成普通的 Gradle task（task 属于执行阶段，太晚）。
// 折中做法是让写入幂等且字节确定（固定 entry 时间戳）：内容未变则不落盘，
// 因此重复配置不产生副作用，也不会打乱 up-to-date 检查。
// 放在 .gradle/ 下：该目录已被 .gitignore 忽略，且不会被 `clean` 任务删除。
val mappingsStub: File = rootDir.resolve(".gradle/mappings-stub.jar")
run {
    val expected = ByteArrayOutputStream().apply {
        ZipOutputStream(this).use { zos ->
            // 固定时间戳（1980-01-01），保证每次生成的字节完全一致
            zos.putNextEntry(ZipEntry("mappings/mappings.tiny").apply { time = 315532800000L })
            zos.write("tiny\t2\t0\tofficial\tintermediary\tnamed\n".toByteArray())
            zos.closeEntry()
        }
    }.toByteArray()

    if (!mappingsStub.isFile || !mappingsStub.readBytes().contentEquals(expected)) {
        mappingsStub.parentFile.mkdirs()
        mappingsStub.writeBytes(expected)
    }
}

dependencies {
    minecraft("com.mojang:minecraft:26.2")
    mappings(files(mappingsStub))
    implementation("net.fabricmc:fabric-loader:0.19.3")
    implementation("net.fabricmc.fabric-api:fabric-api:0.157.0+26.2")

    // Fabric Language Kotlin
    implementation("net.fabricmc:fabric-language-kotlin:1.13.13+kotlin.2.4.10")

    // Gson for config
    include(implementation("com.google.code.gson:gson:2.10.1")!!)
}

tasks {
    processResources {
        inputs.property("version", project.version)

        filesMatching("fabric.mod.json") {
            expand("version" to project.version)
        }
    }

    withType<JavaCompile> {
        options.encoding = "UTF-8"
        options.release.set(25)
    }

    withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile> {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_25)
        }
    }

    jar {
        from("LICENSE") {
            rename { "${it}_${base.archivesName.get()}" }
        }
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25

    withSourcesJar()
}
