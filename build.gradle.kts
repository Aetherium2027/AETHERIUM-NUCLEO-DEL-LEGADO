plugins { java }
group = "aetherium"
version = "1.1.2"
repositories { mavenCentral(); maven("https://repo.papermc.io/repository/maven-public/") }
dependencies { compileOnly("io.papermc.paper:paper-api:26.4.1.build.+") }
java { toolchain.languageVersion.set(JavaLanguageVersion.of(25)) }
tasks.withType<JavaCompile> { options.encoding = "UTF-8"; options.release.set(25) }
tasks.jar { archiveBaseName.set("AETHERIUM-NUCLEO-DEL-LEGADO") }
