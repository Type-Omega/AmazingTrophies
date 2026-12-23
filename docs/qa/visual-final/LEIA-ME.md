# Inspeção visual repetida | candidato final

Repetição em cópia isolada de todas as fontes, Forge 47.4.23 / Java 17 / Minecraft 1.20.1. Xvfb e Mesa llvmpipe. A primeira rodada ficou preservada em [visual](../visual/LEIA-ME.md).

**Resultado:** cliente real aberto, servidor integrado carregado, mundo Creative descartável construído, cinco troféus renderizados por BER e galeria por BEWLR capturada; saída normal e `BUILD SUCCESSFUL`. A galeria confirmou os cinco handlers, Techne, definição sem modelo e fallback de ID ausente. Nenhuma falha do Amazing Trophies foi registrada. Os avisos externos de narrador/Realms não impediram a sessão.

- [Mundo](01-mundo-ber.png) (1400×800): pedestal, OBJ upstream, zumbi, picareta com encantamento, estrutura pedra/lã.
- [GUI](02-itens-bewlr.png) (1400×800): os mesmos cinco handlers, Techne e dois controles.
- [Resultado](resultado.txt) e [log filtrado](cliente.log).
- [Reproduzir](harness/reproduzir.sh). Não abre instância pessoal. O harness de QA é copiado exclusivamente para um projeto temporário.

## Contraprova de sincronização

O harness verificou dois IDs ausentes na API do cliente ao atingir a TitleScreen (depois de loadLocal), escreveu dois arquivos novos dentro da configuração do laboratório, então criou o mundo. As definições foram lidas no lado servidor e sincronizadas para o cliente integrado. Após conexão, as APIs públicas devolveram tanto o troféu `sync-witness` quanto a conquista `sync-achievement`. A evidência distingue snapshots cliente/servidor no mesmo processo; não pretende demonstrar transporte WAN nem compatibilidade num servidor de terceiros.

## Comparação das capturas

A primeira e a segunda rodada têm dimensões idênticas. A comparação RGB antes/depois encontrou 238 pixels diferentes no mundo (0,02125%) e 715 na galeria (0,06384%), concentrados na área da picareta encantada/figura; não houve mudança visível na base e nos casos estáticos dessa fixture. O glint é animado. Isso não mede equivalência pixel a pixel com Minecraft 1.7.10.

## Exatidão da fonte

[Snapshot dos hashes](production-inputs.sha256) preserva as fontes e recursos utilizados. A [comparação posterior com a raiz](comparacao-raiz.txt) identifica apenas dois arquivos mudados durante a execução: teste de regressão e AmazingTrophiesAPI.java. O [delta do prêmio](delta-award.patch) é exclusivamente a entrega de ItemEntity na posição exata quando o inventário está cheio. Ele não altera componentes do BER, BEWLR, resource pack nem autorização/sincronização. Por isso a inspeção visual do snapshot imediatamente pré-ajuste continua pertinente; o último comportamento é avaliado pelo GameTest correspondente.
