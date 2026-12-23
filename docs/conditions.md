# Condições, inventário e IDs 1.7.10 → 1.20.1
A lista de referência é a chamada a `registerConditionHandlers()` da revisão upstream `d0bd417592babc6ec278458873b72f2331820c4b`. A classe de interação com blocos existia, mas nunca era registrada: `block.interact` continua inválido. Não existe troféu pré-instalado; os exemplos de `docs/examples/legacy` não entram no JAR.

|Tipos (26)|Sinal no servidor e filtros|
|---|---|
|`achievement`|Conquista de advancement vanilla, de outro mod (ID completo) ou achievement do pack (ID legado, inclusive encadeamento). `achievement.openInventory` é registrado na primeira abertura da tela de inventário: um pacote C→S sem alvo ou ID de prêmio, verificado no servidor.|
|`attack.entity`, `attack.player`, `kill`, `death`, `interact.entity`|Ataque, morte e interação Forge; valor mínimo de dano, fonte e listas de entidades conforme o tipo. Aceitam nome de mensagem de dano legado ou ID moderno. Interagir considera a mão principal, como a única mão em 1.7.10.|
|`block.place`, `block.break`|Estado colocado/quebrado, ID e meta ou wildcard 32767; FakePlayer excluído como no original.|
|`explosion`, `fall`, `heal`, `xp`, `lightning`, `enderpearl`|Origem direta da explosão e **raio real**, distância de queda, cura, valor do orbe de XP, raio atingindo o jogador e distância efetiva da pérola. Limiares são inclusivos.|
|`item.drop`, `item.pickup`, `item.craft`, `item.smelt`, `item.use.start`, `item.use.stop`, `item.use.finish`|Eventos de arremesso, coleta concluída, fabricação, forno e uso. `meta` diferencia desgaste/variantes quando aplicável; SNBT opcional exige correspondência de composto, não correspondência parcial.|
|`inventory.add`, `inventory.remove`, `inventory.total`|Diferenças de contagem do jogador, somando main, armadura, mão secundária, grade pessoal 2×2 e cursor. Sem ouvintes ativos não há varredura. Primeira leitura estabelece linha de base sem prêmio. Troca entre slots não é adição. A condição de total é avaliada **somente após aumento**.|
|`container.open`, `dimension.join`|Abertura real de menu e entrada do jogador na dimensão; IDs de menu, nível/tipo modernos, aliases clássicos e classes modernas de menu. O evento de menu agora informa uma abertura, não uma consulta repetida de uso. A deduplicação é por jogador, não entre jogadores diferentes.|

## IDs e migração
- `minecraft:dye` + meta 4 → lapis lazuli, `minecraft:coal` + meta 1 → carvão vegetal, `minecraft:potion` + meta 16421 → poção arremessável de cura II. As variantes de bloco usam as tabelas de *flattening* do Minecraft, não a ordem dos blockstates no registro atual.
- Identificadores modernos de entidades são preferíveis. Nomes clássicos comuns e nomes de classes vanilla reconhecíveis, como `Zombie`, `net.minecraft.entity.passive.EntityCow` e `MinecartSpawner`, têm tradução. Classes modernas externas existentes são comparadas pela classe exata, não por subclasses. Classes e IDs perdidos de outros mods exigem edição no pack.
- Dimensões `-1`, `0` e `1` e os três providers vanilla clássicos são reconhecidos. Números e classes de dimensões de terceiros não têm equivalência estável: use o ID moderno do nível ou tipo de dimensão.
- `inventoryScanInterval` em `config/amazingtrophies-common.toml` herda a opção externa de GTNHLib: padrão 5 ticks, faixa 1–200. O inventário moderno inclui offhand; o mod é standalone e não inclui Baubles/Curios. Não há varredura de slots privados de outros mods. Alterações que se anulam entre duas amostras não geram prêmio, como no upstream.
- `achievement.openInventory` tem sinal próprio porque já não existe uma estatística vanilla equivalente. Para outras conquistas antigas removidas sem equivalente exato, use um advancement atual ou um achievement explícito de datapack; não há substituição por uma tarefa apenas parecida.
- Como em 1.7, troféus são repetíveis; o servidor mantém o progresso nativo dos advancements. Os nomes `type`, `meta`, `count`, `targets`, `entities`, flags de allow/deny list e demais campos continuam válidos.
- O GameTest cobre eventos reais do barramento Forge e filtros, além dos testes de colocação/NBT/comando do port. Isso não é playtest humano nem uma medição visual.

Aliases de conquistas antigas com correspondentes modernos: acquireIron, diamonds, portal, theEnd, theEnd2, fullBeacon, enchantments, returnToSender, blazeRod, potion, spawnWither e snipeSkeleton (prefixo `achievement.`). Usam os sinais dos advancements modernos, não simulam todos os detalhes de 1.7.10. `achievement.openInventory` como pré-requisito consulta o sinal persistente específico; na GUI ele pertence à aba moderna. Outras conquistas antigas devem referenciar um objetivo atual ou uma definição própria.

A estrutura SNBT de troféu é a mesma; itens exibidos que usam `ench` legado passam pelo DataFixer vanilla para o formato moderno, assim como poções e variantes de itens antigos. Não há conversão universal de NBT de entidades/mods de terceiros.
