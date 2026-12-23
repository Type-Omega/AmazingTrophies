# Amazing Trophies — port para Type Omega

Mod standalone para Minecraft 1.20.1, Forge 47.4.23 e Java 17. Não exige GTNHLib, Angelica, TypeOmega-Lib ou PlanOmega. Usa o [upstream LGPL](https://github.com/GTNewHorizons/Amazing-Trophies/tree/d0bd417592babc6ec278458873b72f2331820c4b), cuja malha e textura foram mantidas byte a byte. Licença LGPL v3; créditos e fonte correspondentes em LICENSE e THIRD_PARTY_NOTICES.md.

## Começar

Instale apenas o JAR do mod em um perfil Forge 1.20.1. **O original não fornece catálogo de troféus.** Defina-os em `config/amazingtrophies/trophies/` (subpastas aceitas) ou em datapack: `data/<namespace>/amazingtrophies/trophies/<arquivo>.json`. O campo `id` é a identidade estável; não o renomeie depois de entregar um troféu.

Exemplo `config/amazingtrophies/trophies/primeira_picareta.json`:

```json
{
  "id": "primeira_picareta",
  "condition": { "type": "item.craft", "item": "minecraft:diamond_pickaxe" },
  "model": { "type": "item", "registryName": "minecraft:diamond_pickaxe" }
}
```

O mod cria automaticamente `config/amazingtrophies/{trophies,achievements,lang,models,textures/blocks}`. Coloque traduções personalizadas em `lang/pt_br.json`, com chave `tile.amazingtrophies.trophy.primeira_picareta.name`. Arquivos `.lang` legados também são lidos pelo pack de recursos. Modelos sem namespace usam `amazingtrophies:models/`; texturas sem namespace usam `amazingtrophies:textures/blocks/`. Nomes de recurso do Minecraft precisam ser válidos em 1.20.1.

## Comandos (nível 4, como no original)

- `/trophy list`: mostra IDs registrados, ou erro se vazio.
- `/trophy award primeira_picareta`: entrega a quem executa, sem nome/data.
- `/trophy award primeira_picareta @s true`: registra placa com jogador e data.
- `/trophy award primeira_picareta Jogador true`: mesmo comando com alvo explícito (adequado para recompensa de quest no console). Troféus são repetíveis, sem um registro artificial de desbloqueio único.
- Se o inventário estiver cheio, o troféu é solto na posição do jogador. Colocar, minerar e pegar com botão central mantém a identidade e a placa.
- `/reload`: relê as definições no servidor e sincroniza clientes conectados. Recursos gráficos customizados precisam existir no resource pack do cliente; use F3+T para recarregar os assets. O original usa config local; não transfere arquivos externos de arte.

## Modelos e achievements

Tipos: `pedestal`, `basic` (OBJ/Techne), `entity`, `item`, `complex`. Os campos e valores padrão estão em [docs/port-map.md](docs/port-map.md); exemplos históricos e inválidos, para referência, em `docs/examples/legacy/` (nunca instalados automaticamente).

Achievements em `config/amazingtrophies/achievements/` ou `data/<ns>/amazingtrophies/achievements/`:
```json
{
  "id":"minha_conquista",
  "page":"Type Omega",
  "x":1,
  "y":2,
  "icon":{"registryName":"minecraft:diamond"},
  "condition":{"type":"item.pickup","item":"minecraft:diamond"}
}
```
O ID moderno é `amazingtrophies:achievement/minha_conquista`; IDs arbitrários incompatíveis com ResourceLocation são codificados no caminho. `parent`, `isSpecial`, `x/y`, página e ícone são preservados na conversão. O progresso é salvo nos advancements nativos; troféus continuam repetíveis e podem usar o gatilho `achievement` com o ID da conquista. O Minecraft 1.20.1 não contém a tela de achievements 1.7.10; a representação em abas e os pais entre páginas dependem da árvore de advancements moderna. IDs antigos sem equivalente comprovado precisam ser migrados, não substituídos por tarefas parecidas.

As 26 condições originais registradas e a migração de itens/blocos/dimensões estão em [docs/conditions.md](docs/conditions.md). O sinal de abertura do inventário usa um pacote próprio e persiste uma vez por jogador. O polling padrão de inventário é a cada 5 ticks; a opção `inventoryScanInterval` está em `amazingtrophies-common.toml`. Não há sons ou partículas próprias no upstream; o glint de item encantado é o efeito vanilla.

## Build e QA

```sh
./gradlew compileJava
./gradlew build --no-daemon
./gradlew runGameTestServer --no-daemon
python3 tools/check_assets.py
```

Os GameTests usam o source set separado `gameTest`, fixtures nunca incluídas no JAR principal. Consulte [relatório de validação](docs/qa/RELATORIO.md) e [capturas reais finais](docs/qa/visual-final/LEIA-ME.md). O port foi mantido local para revisão da autora; sem instalação automática no Type Omega.
