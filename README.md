# Amazing Trophies — Type Omega port

Standalone Forge 1.20.1 port of [GTNewHorizons/Amazing-Trophies](https://github.com/GTNewHorizons/Amazing-Trophies/tree/d0bd417592babc6ec278458873b72f2331820c4b), originally by glowredman. Minecraft 1.20.1 / Forge 47.4.23 / Java 17. Mod ID: `amazingtrophies`.

The port retains the original pedestal OBJ and PNG, the five model types, legacy trophy NBT, JSON definitions and `/trophy award`. There is no bundled trophy catalogue. Legacy achievements use Minecraft's modern advancement system. See the [Portuguese documentation](README.pt-BR.md), [port map](docs/port-map.md), [conditions](docs/conditions.md) and [local QA report](docs/qa/RELATORIO.md).

```sh
./gradlew compileJava
./gradlew build --no-daemon
./gradlew runGameTestServer
```

The production JAR is in `build/libs/`. GameTest fixtures, developer examples and visual harness are not included in that JAR. LGPL v3; see [LICENSE](LICENSE) and [third-party notices](THIRD_PARTY_NOTICES.md).
