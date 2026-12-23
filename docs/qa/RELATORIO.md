# Amazing Trophies — relatório do port local

**Objetivo:** candidato local para revisão, não publicado. Minecraft 1.20.1, Forge 47.4.23, Java 17 (Azul 17.0.20 observado no GameTest). Mod ID `amazingtrophies`, namespace Java `com.typeomega.amazingtrophies`. Repositório local `~/MineProjects/AmazingTrophies`, independente do modpack. Upstream auditado: [GTNewHorizons/Amazing-Trophies d0bd417592babc6ec278458873b72f2331820c4b](https://github.com/GTNewHorizons/Amazing-Trophies/tree/d0bd417592babc6ec278458873b72f2331820c4b). Licença LGPL v3, autoria glowredman, créditos Colen e contribuidores preservados. Dois subagentes GPT-6.2 Astra Ultra em paralelo: pesquisa/arquitetura e scaffold/assets; posteriormente renderer e condições, sem subdelegação. Coordenador integrou API, bloco, NBT, definições/datapack, comandos, advancement, build e QA.

## Inventário e implementação

| Área | Resultado |
|---|---|
| 48 fontes Java originais (incluindo classes derivadas de API) | [Port map por classe](../port-map.md). Reimplementadas em classes modernas consolidadas, sem depender de GTNHLib ou Angelica. |
| Bloco/item/BE | `amazingtrophies:trophy`, 16 orientações, seleção e colisão originais, dureza 1, sem ticker, sem GUI própria, imóvel por pistão; colocação, pick block, drop e update packet. |
| Render | BER/BEWLR, cinco handlers registrados: pedestal, basic OBJ/TCN, entity, item, complex. Placa com nome e data até 32 blocos, rotação e escala; glint vanilla. Não há partículas, sons ou iluminação personalizados no upstream. |
| Assets | OBJ e PNG originais idênticos por SHA-256, 72 vértices / 132 faces, PNG 32×32. Blockstate, item model e descritor para Forge moderno; 12 chaves em cada `en_us`, `pt_br`, `zh_cn` (11 originais + alias moderno). |
| Condições | [26 IDs do bootstrap](../conditions.md). `block.interact` documentado mas não registrado no original, portanto não habilitado. Ouvintes Forge, inventário, validação, aliases comprovados, avanço através de vanilla Advancements, integração extensível. |
| NBT | `trophyID` string, `uuid` string, `name` string, `time` long no raiz do ItemStack e da BE; sem descrição no prêmio por padrão. Sem novo formato de troféu incompatível. |
| Config/JSON | `config/amazingtrophies/{trophies,achievements}` e pack de assets local (inclui .lang legado); datapack adicional solicitado, primeira definição válida por ID, reload/sync. Não há catálogo padrão no JAR, como no original. |
| Comandos | `/trophy list`, `/trophy award <id> [player] [withDesc]`. Permissão 4, IDs incluindo dois-pontos, alvo explícito, com/sem placa, repetível, lista vazia/ID inválido. Não interage com as quests do modpack nem modifica TypeOmega/TypeOmega. |

## Testes (execução real)

- Scaffold `compileJava --no-daemon` passou em 8s; integração compilou no Forge exato.
- Primeira tentativa GameTest: Gradle retornou 0 embora Forge não encontrasse o entrypoint do mod exclusivo de teste. Não conta como PASS; corrigido com classe @Mod de QA e diretórios separados.
- Segundo gate: 5 GameTests, 3 PASS, 2 falhas reais. Poção legada meta 16421 perdia bits no DataFixer por ausência do composto `tag`; provado o diferencial Mojang (ver `legacy-potion-differential.txt`) e corrigido. O teste de achievement usava FakePlayer, a quem Forge expressamente proíbe conceder advancement; substituído por ServerPlayer real não conectado à rede no fixture, sem modificar produção para burlar proteção. Terceiro gate após correções: 5/5.
- Gate posterior `gametest-final.log`: **5/5**, incluindo contraprova de encantamento `ench` legado e aliases modernos, rejeitando equivalência inventada. Gate `gametest-gate.log`: **5/5**, 11 troféus e um achievement QA, duplicata inválida descartada, primeira válida retida e segunda válida recusada. Essas duas mensagens ERROR são esperadas da fixture, não asserções de regressão.
- Cinco métodos efetivamente executados: `placementRotationNbtAndDrops` (BlockItem, yaw 67,5°→13, BER, caixas, NBT disk/packet/pick/drop e metadata p/ modelo), `commandAwardAndAchievement` (lista, comando com/sem owner, parent gate e award do advancement→troféu), `forgeEventFilters` (limiares XP/explosão, ataque entidade, carvão/charcoal, craft, repetição), `compareWholeInventory` (64+1 entre inventário e crafting, mover para cursor não duplica, remove), `legacyIdsAndRejections` (dye, wool, web, potion, enchantment, aliases, configurações inválidas). Fonte de teste em `src/gameTest/`, separada do JAR.
- Cliente Minecraft de desenvolvimento: [capturas do primeiro passe](visual/LEIA-ME.md), BER no mundo com 5 modelos, BEWLR no GUI com 5 modelos, Techne sintético, definição sem modelo e ID desconhecido; asset pack de config/labels e glint real. Roteiro, captura e log verificáveis por SHA. A primeira galeria precede a evolução do protocolo de snapshot; a [segunda rodada visual](visual-final/LEIA-ME.md) confirmou a sincronização final e os mesmos modelos.
- Build `./gradlew build --no-daemon` (incluindo reobfJar/sourcesJar) passou novamente no gate definitivo; veja build.log e hashes abaixo.

## Gates definitivos e binário

- `gametest-release.log`: **5/5 testes requeridos aprovados**, JVM dedicada de QA inicializada com Forge 47.4.23/Java 17, encerrada com salvamento além do resultado. Nova asserção: inventário totalmente cheio, comando entrega **um** ItemEntity na posição exata do jogador, sem consumo/perda adicional; comando, NBT, rotação, metadata e advancement continuam verdes. O build posterior alterou **somente pacote de licenças**, sem mudar código ou fixtures.
- `./gradlew build --no-daemon` passou em 5 s com reobfJar e sourcesJar; `build.log` é o resultado definitivo. A tentativa anterior ao incluir o texto GPL pela segunda vez foi rejeitada pelo Gradle por membro duplicado; removida cópia idêntica, mantido GPL upstream incorporado e Apache do wrapper. Nenhum teste funcional rebaixado.
- [Visual final](visual-final/LEIA-ME.md): duas capturas 1400×800 em cliente real e **testemunhas de sincronização PASS**. IDs de uma conquista e um troféu não existiam no snapshot pré-conexão, foram adicionados somente depois da TitleScreen, lidos pelo servidor e vistos na API do cliente integrado. Atualização sem alterar renderer. O único delta Java posterior da fonte visual foi o fallback ItemEntity, validado no GameTest final. Assets estáticos mantidos; diferenças entre capturas de 0,02125% e 0,06384% em região de animação/glint. Não é equivalência pixel a pixel com 1.7.10.
- `build/libs/amazingtrophies-0.1.0.jar`: **160.621 bytes, 83 membros únicos, CRC OK**, SHA-256 `b3ee9c0a2f21e800c8aa3a02471f972f744931a1a44187a0423ea98797c21c9f`. JAR reobfuscado, nenhum mod/classes/dados QA, nenhum catálogo dev. Licenças LGPL/GPL/Apache e créditos dentro. Fonte `build/libs/amazingtrophies-0.1.0-sources.jar`: 71.422 bytes, 57 membros e SHA-256 `61e4fe80521ac71c6dca4fa2c99b79b9ec6cfba9379933e568a4445f3adf6914`.
- OBJ `567c1cc6e1bdb662129313bb4b0840b44cdb95c09a5a00e3a631c27503e630c9`; PNG `612827355247a846e268b2d3a3131456edca523e72ddf7c41df365a941594b89`. Mesmos bytes dos arquivos do commit, conferidos também dentro do JAR. Manifesto completo em `docs/qa/SHA256SUMS` (rode a partir da raiz).
- Não foi executado um servidor remoto com modpack Type Omega nem instalado o JAR no Prism do autor; os testes reais de cliente e servidor integrado foram com a fonte de desenvolvimento correspondente, GameTest em processo separado. O artefato de distribuição foi verificado por reobfuscation/CRC/hashes e metadados, não homologado em um save real.

## Compatibilidade e desvios deliberados da era 1.7.10

Fidelidade a **comportamentos e dados** do commit, não equivalência pixel a pixel entre OpenGL 1.7 e Forge moderno. Sem catálogo de troféus, efeitos sonoros/partículas ou receitas inventadas. O wiki tem capturas de pedestal de outra revisão; a fonte de verdade é o OBJ/PNG do commit.

- Achievements foram removidos de Minecraft e viraram Advancements. Preservam ids mapeados, condições, icon, parent gate, posição x/y e página via raiz/aba, mas cross-page parent, estilo/GUI e layout vanilla não são idênticos. Conquistas removidas sem equivalente exato devem ser reescritas em definições modernas; aliases diretos documentados. Abertura real de inventário é simulada pelo sinal persistente do cliente ao servidor, não pelo antigo stat ausente. No Forge não há API de award de advancement para FakePlayer.
- Registry names, classes de entidade, dimensão numérica e metadata 1.7 de mods terceiros não têm tradução universal. Usamos mapeamentos vanilla/DFU e rejeições claras; NBT de terceiros pode precisar migração. O renderer moderno utiliza modelos baked/entidade do próprio Minecraft; blocos com TESR especial de outros mods, formatos de modelo custom de terceiros e estados de entidade excepcionais não foram exaustivamente certificados. A etiqueta pode variar com textura/fonte moderna.
- `disableVBO` mantém opção para dispensar cache de geometria complexa; VertexConsumer substitui VBO/GL11 legado. A varredura de inventário usa 5 ticks configuráveis, inclui offhand e grade, não lê slots privados Baubles/Curios ausentes. Deduplicação de abertura de menu é por jogador, evitando interferência global.
- Um ID de troféu que deixar de existir é mantido no NBT, diferentemente do original que poderia apagá-lo ao minerar. UUID inválido é preservado para diagnóstico/correção, sem crash. Nome atualizado é exibido pelo cache de jogador, sem mutar silenciosamente o ItemStack no tooltip no cliente. Proteções vanilla de Adventure Mode continuam respeitadas.
- Assets gráficos customizados devem existir também no cliente; o snapshot sincroniza definições, não transfere arquivos arbitrários. Limite de snapshot 8 MiB com log explícito em excesso. Sem dependências de mods de terceiros. O JAR não converte um save inteiro 1.7.10; a adaptação de dados embutidos é intencionalmente limitada a registros/formatos conhecidos.

## Reprodução

```sh
cd ~/MineProjects/AmazingTrophies
./gradlew compileJava
./gradlew runGameTestServer --no-daemon
./gradlew build --no-daemon
python3 tools/check_assets.py
```

O GameTest roda em `run/gametest/`; cliente em `run/client/`; servidor dev em `run/server/`; não usar saves pessoais. A versão reobfuscada deve ser a única instalada. Não há mods de QA na distribuição. Revisão humana de quests (config do futuro modpack), ambientes com mods externos específicos e screenshots lado a lado de 1.7.10 ainda pendentes. A publicação e qualquer alteração do TypeOmega estão expressamente fora desta sessão.
