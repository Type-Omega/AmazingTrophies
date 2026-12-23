# Amazing Trophies — mapa do port
Fonte auditada: [GTNewHorizons/Amazing-Trophies, master d0bd417](https://github.com/GTNewHorizons/Amazing-Trophies/tree/d0bd417592babc6ec278458873b72f2331820c4b). O mapa descreve contratos do **original**, não certifica implementação nem teste do port. Destino: Minecraft 1.20.1, Forge 47.4.23, Java 17; `com.typeomega.amazingtrophies`, ID `amazingtrophies`. Licença do repositório: LGPL v3; manter arquivo LICENSE, créditos glowredman e Colen e origem dos recursos derivados.

## Bloco, item e comando

Um único bloco/item `amazingtrophies:trophy`, uma BE (origem `amazingtrophies.trophy`), sem ticker. Não existe catálogo embutido, receita, pedestal como bloco separado, menu, som próprio, partículas próprias ou luz emitida. O efeito luminoso do item encantado é o glint; sem aura permanente. Não distribuir os exemplos dev como troféus de sobrevivência.

- `BlockTrophy`, `ItemBlockTrophy`, `MaterialTrophy` → BaseEntityBlock + BlockItem; dureza 1, mapa madeira, não opaco, imóvel por pistão. Colisão em pixels: corpo (2,1,2)-(14,5,14), base (1,0,1)-(15,1,15); seleção só na base. Não há interação direita especial. Harvest e pick retornam um item com dados da BE. Não dropar de novo em onRemove. Colocação `round(-yaw/22.5F) & 15` → propriedade ROTATION 0..15; não inverter o sinal.
- `TileEntityTrophy` → BlockEntity, sem tick, update tag/pacote na colocação, carga e chunk. Tags no **raiz** do item e da BE: `trophyID` (String arbitrária), `uuid` (String UUID padrão com hífens), `name` (String), `time` (Long epoch ms real). Bloco sempre grava time, inclusive 0. Sem owner não inventar uuid/data. Nome do cache pode substituir nome salvo; não consultar serviço externo. UUID inválida gera diagnóstico e não deve derrubar mundo. ID não resolvido no original vira props=null, desenha pedestal, deixa de ser serializado ao mineração.
- `CommandTrophy`: único comando `/trophy list` ou `/trophy award <id> [player] [withDesc]`, permissão herdada do CommandBase (4); console requer alvo explícito; sugestões award/list, IDs, online, true/false. Lista vazia dá erro; ordem de inserção. `false` ou omitido entrega item apenas com ID; `true` registra os quatro campos. Entrega à mochila ou cria ItemEntity na posição exata se cheia. Repetível; não há livro persistente de unlocks nem comando `spawn`; esta é a interface para quests.

## Classes de infraestrutura e API

|Origem (prefixo glowredman.amazingtrophies)|Contrato a preservar / adaptação|
|---|---|
|AmazingTrophies|Registro bloco/BE, eventos, ciclo de registro, 26 tipos ativos; GTNHLib era obrigatória e Angelica opcional; não é necessário instalar ambos no destino.|
|ConfigHandler|Gson; árvores config/amazingtrophies/{achievements,trophies}; .json case-insensitive, recursão de diretórios antes de arquivos por nível, nome lexicográfico case-insensitive; erro localizado, demais entradas continuam. Conjuntos aceitam escalar ou array.|
|AssetHandler, ClientHandler|config/amazingtrophies atua como resource pack desse namespace (lang/, models/, textures/blocks/); criação das pastas no cliente; caminho sem namespace usa defaults da classe de modelo. Separar cliente físico de dedicado.|
|TrophyHandler|JSON id obrigatório, condition e model opcionais; cada objeto define type. Validar modelo no cliente. Duplicata não substitui primeira entrada.|
|AchievementHandler|id,x,y,icon obrigatórios; page/parent/condition opcionais; isSpecial=false; criar páginas faltantes, registrar pais antes dos filhos.|
|api.AmazingTrophiesAPI|Registries ordenados de achievements e trophies, consulta, getTrophyWithNBT, awardTrophy, duas instâncias por tipo de condição (achievement/trophy), fornecedores de modelos client-only; proteger dedicado.|
|api.AchievementProperties (+ Builder), api.TrophyProperties|Primeira guarda página/x/y/parent/isSpecial/ícone/id e registro idempotente; segunda guarda modelHandler e id. Model known + null = não renderiza **segundo código**, apesar do wiki; desconhecido = pedestal.|
|api.ConditionHandler, api.ItemDefinition|parse(id,json), owner, callback compartilhado; ItemDefinition constrói stack registryName/meta/nbt, wildcard 32767.|
|api.TrophyModelHandler, api/package-info.java|Contrato cliente parse/render/bounding box extensível; versão da API exposta. Reference.VERSION é gerada (não é arquivo Java no Git).|

Não há ForgeConfigSpec/TOML de configurações de jogo no upstream. Há a propriedade de JVM `-Damazingtrophies.disableVBO=true` para dispensar VBO. APIs de render buffer 1.20.1 não têm objetivo de reproduzir OpenGL imediato. Datapacks são uma entrada **nova** solicitada, paralela a config, não uma estrutura upstream. Servidor e cliente precisam concordar com definições; recursos gráficos customizados permanecem no resource pack do cliente. Achievements → Advancements com critério acionável pelo handler, tradução, pré-requisito realmente verificado, tela de advancement (layout, notificações e estilos 1.20.1 próprios). Nomes/classpaths/dimensões/metadata 1.7 não têm mapeamento universal; para antigos IDs só converter quando explícito. Não prometer conversão do mundo 1.7.

## Condições (17 fontes; 26 tipos registrados)

|Classe e variantes|IDs e critérios|Evento/adaptação 1.20.1|
|---|---|---|
|AchievementConditionHandler|achievement: id implícito = id da definição; só primeira conquista|AdvancementEarnEvent, mapear ids legacy conhecidos|
|AttackConditionHandler.Entity/.Player, DamageInfo|attack.entity / attack.player; damage mínimo bruto=0, damageTypes/entidades + flags de allowlist=false, classe exata. Dano indireto é atribuído ao dono.|LivingAttackEvent com atacante responsável; prioridade menor|
|BlockConditionHandler.Break/.Place/.Interact|block.break / block.place; block (fallback id), meta wildcard 32767; exclui FakePlayer. **block.interact tem implementação e wiki, mas o bootstrap não o registra**.|BreakEvent/EntityPlaceEvent; não habilitar extra silenciosamente.|
|DeathConditionHandler (+DeathInfo)|death: sources, isSourcesAllowList=false|LivingDeathEvent da vítima jogador|
|EntityInteractConditionHandler|interact.entity: targets (classe exata; exigido pelo código)|PlayerInteractEvent.EntityInteract|
|ExplosionConditionHandler|explosion: size≥limiar 0, autoria jogador|ExplosionEvent.Detonate e autoria da explosão|
|FallConditionHandler / HealConditionHandler|fall.distance / heal.amount, cada mínimo default 0|LivingFallEvent / LivingHealEvent|
|InventoryChangedHandler.Add/.Remove/.Total|inventory.add/remove/total: item, meta=32767, count=1; total só em incremento. Agrupa inclusive >64; ignora NBT; GTNHLib inspecionava jogador em lotes (default 5 ticks), armadura, grid 2×2, cursor e Baubles se presente.|Comparar snapshots servidor/por jogador; definir política off-hand/Curios (não havia offhand; Baubles não é uma dependência no destino).|
|ItemConditionHandler.Craft/.Drop/.Pickup/.Smelt|item.craft/drop/pickup/smelt: item obrigatório, meta=32767, nbt SNBT optional; comparação com NBT quando informado.|ItemCraftedEvent/ItemTossEvent/ItemPickupEvent/ItemSmeltedEvent|
|ItemUseConditionHandler.Start/.Stop/.Finish|item.use.start/stop/finish: mesmos filtros|LivingEntityUseItemEvent.{Start,Stop,Finish}|
|JoinWorldConditionHandler|dimension.join: exatamente um id inteiro OU provider classe.|EntityJoinLevelEvent, mapear -1/0/1 e providers vanilla; moderno aceita chave de nível. Não adivinhar dimensão modada.|
|KillConditionHandler (+KillInfo)|kill: targets, isTargetsAllowList=false; exige atacante jogador|LivingDeathEvent da vítima|
|OpenContainerConditionHandler|container.open: containers, nomes de classe exatos. Legado verifica simultaneamente Result != DENY e deduplica a última classe globalmente.|PlayerContainerEvent.Open, mapear nomes legados conhecidos e evitar cruzar jogadores.|
|PickupXPConditionHandler|xp: amount mínimo default 0, UMA orbe|PlayerXpEvent.PickupXp|
|StruckByLightningConditionHandler|lightning: sem opções|EntityStruckByLightningEvent|
|ThrowEnderpearlConditionHandler|enderpearl.distance: distância em 3D, mínimo default 0, comparação quadrática|EntityTeleportEvent.EnderPearl|

Troféu por evento não deduplica por jogador; a conquista do vanilla controla se a conclusão é nova. O timestep de inventário e outras classes de mods mudaram: se não houver suporte a algum caso, documentar em vez de simular sucesso.

## Renderização: um renderer de bloco + um de item, cinco handlers

- `RendererTrophy` → BlockEntityRenderer e BEWLR do mesmo desenho. Centro da BE (x+.5,y+.5,z+.5), giro positivo de 22.5° por estado. Texto da BE só se distância do centro à câmera ≤32; item usa giro 12, mão/equipado renderiza sobre centro +.5 e drop/inventário no centro do transform local. Não duplicar pedestal com baked model e BER.
- `PedestalTrophyModelHandler`, `FontBatch` → malha OBJ + PNG originais, sem cubo substituto; texto se nome não vazio e time != 0. Após giro, rodar +180° Y, traduzir (0,−.5,.376), escalar (.00625,−.00625,.00625), preto centralizado; nome em y=−34, data local ISO em y=−24; tooltip usa data e hora locais. Sem placa separada.
- `BasicTrophyModelHandler`, `ModelWrapper` (ModelCustomWrapper/Ext) → pedestal + OBJ (inclusive UV/normais) ou Techne TCN conforme modelos legados; prefixar nomes sem namespace com models/ e textures/blocks/. Imagem não vem em atlas de sprites ao renderizar OBJ com textura independente. Não confundir modelo básico com o próprio pedestal.
- `EntityTrophyModelHandler` → figura somente cliente, com SNBT da entidade, não inserir no mundo, não criar bossbar/som. Yoffset −.1875, yawOffset 180, scale .34375; azimute = offset − 22.5×rotation; alinhar cabeça/corpo/vetores do dragão.
- `ItemTrophyModelHandler` (+Render interno) → ItemRenderer context estático com NBT, glint natural, sem flutuação. x/z=0, yaw=0, yOffset=scale×.125−.1875; scale=.6875 item, 1.375 bloco antes dos fatores legados (.5 item/.25 bloco). Considerar transformação real do modelo moderno para não duplicar escala. Modelo colorido e NBT/foil do item, não Tint fixo.
- `model.complex.ComplexTrophyModelHandler`, `BaseModelStructure`, `GeneratedModelStructure`, `CustomRenderBlocks`, `RenderFacesInfo`, `RenderHelper` (+RenderHelperVBO): keys/metadata/structure retangular; transpose=false troca os dois primeiros eixos só se true; em seguida inverte cada array interno. Em structure[x][vertical].charAt(depth), espaço é ar; reservar largura/profundidade 12/16 e altura 11/16, escala uniforme mínima, centralizar e rotacionar Y=−90°+22.5×rotation. skipHalfOffset desloca (+.5,+.5,+.5) antes de escala. Faces completamente internas são omitidas, transparentes não escondem vizinhos. Recarregamento invalida cache com UV antigas.
- AABB: custom/basic/pedestal centre±4.5 upstream; item raio |scale| em offsets unido ao cubo, entity maior dimensão×|scale|, complex centro±.75 XZ e ±.5 Y. AABB com props/handler ausente é o bloco.

## Inventário dos recursos

Distribuídos: models/trophy_pedestal.obj (72 posições, 78 normais, 288 UVs, 132 faces; SHA-256 567c1cc6e1bdb662129313bb4b0840b44cdb95c09a5a00e3a631c27503e630c9), textures/blocks/trophy_pedestal.png (32×32 RGBA, 612827355247a846e268b2d3a3131456edca523e72ddf7c41df365a941594b89), lang/en_US.lang (11 chaves abaixo); META-INF/amazingtrophies_at.cfg (4 antigas liberações para inventário de crafting, pack padrão, glint e renderDroppedItem); mcmod.info. Não há blockstate JSON, item model JSON, som, particle definition, datapack nativo, tradução PT/ZH ou textura adicional no JAR original. Novos JSON de estado/recurso e traduções PT-BR/ZH-CN são adaptações, não arte legada copiada. Wiki/img tem 9 imagens de referência, não texturas do mod.

Chaves base: tile.amazingtrophies.trophy.name, tile.amazingtrophies.trophy.name.desc, tile.amazingtrophies.trophy.time.desc, tile.amazingtrophies.trophy.unknownUsername.name.desc, tile.amazingtrophies.trophy.unknownUsername.time.desc, amazingtrophies.uuid.invalid, commands.trophy.usage, commands.trophy.award.success, commands.trophy.award.wrongTrophyID, commands.trophy.list, commands.trophy.list.empty. Tradução de troféu dinamicamente em tile.amazingtrophies.trophy.<id>.name. Reformatar %1$tF / %1$tT previamente para translatable moderno (só %s).

Apenas dev, run/client/config/amazingtrophies: en_US.lang e de_DE.lang (achievement.test, achievement.test.desc, achievement.test2, achievement.test2.desc); models/model.obj, textures/blocks/texture.png, achievements/achievement.json e fixtures de trophies/test (válidas e inválidas de propósito). SHA e inventário reproduzíveis: git ls-tree -r --name-only d0bd417; git grep 'registerConditionHandler(' -- '*/AmazingTrophies.java'; SHA256 com sha256sum. A inclusão de dados de teste na instalação padrão alteraria o comportamento.
