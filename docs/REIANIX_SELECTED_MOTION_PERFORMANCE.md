# Seleção revisada após a PR 527

Base: main, após PR 526. A PR 527 não foi mesclada nem reaplicada integralmente.
Implementação própria do ReiAnix, sem incorporar código do Nuvio.

## Desempenho (15)
1, 4, 5: reter Home, Biblioteca e Busca, seus componentes e estado de rolagem.
7, 12, 13: calcular as seções da Home em background, manter a projeção anterior
e apresentar conteúdo prioritário primeiro.
8, 9, 10, 11: atualizar os IDs afetados no catálogo, agrupar notificações sem
perder IDs e publicar o primeiro resultado sem espera adicional.
15: reaproveitar pincéis do shimmer no cache de desenho, sem alterar a aparência.
18, 19: gerador manual de Baseline e Startup Profiles, sem regras fictícias.
20, 22: centralizar os tempos selecionados e calcular a física pelo tempo decorrido.

Excluídos: 2, 3, 6, 14, 16, 17, 21. Todas as abas visitadas são medidas e
herdam o ciclo de vida normal, sem nova suspensão de coletas. Apenas a aba
exibida é posicionada para evitar interferência de toques; diálogos das abas
ocultas não devem interceptar gestos. Não há política adicional de recomposição.
A análise, resolução e cache do fundo cinematográfico permanecem da main.
Application e tarefas de inicialização permanecem da main. O relógio existente
da barra permanece ligado ao movimento. Downloads, fontes, concorrência,
decodificação e pipeline de thumbnails não foram alterados.

## Visual (9)
2, 3, 4, 5, 7, 8: deformação, expansão, acompanhamento do dedo, retorno,
reflexo e refração da barra, preservando as dimensões, ícones, cores, rótulos
e o blur preexistente.
15: troca direta entre Home/Biblioteca/Busca sem fade/scale da tela inteira.
16: fade simultâneo dos controles do player em 250/200 ms.
17: revelação inicial.
Não alterar as especificações internas das Configurações, menus, detalhes
nem os parâmetros da transição compartilhada dos pôsteres. A integração
das abas retidas usa a transição compartilhada padrão da main.

## Perfis
Coletor no módulo macrobenchmark existente, em aparelho físico autorizado
com biblioteca configurada e idioma pt-BR:
```sh
gradle -p android :macrobenchmark:connectedBenchmarkAndroidTest \
 -Pandroid.testInstrumentationRunnerArguments.class=com.reianix.macrobenchmark.ReiAnixProfileGenerator
```
Consolidar as regras baseline dos dois trajetos em
android/app/src/main/baseline-prof.txt e as regras startup somente do trajeto
startup em android/app/src/main/startup-prof.txt. O perfil real ainda não
foi coletado. Nenhum workflow de emulador foi adicionado.

Sem execução ou acompanhamento de CI; a fluidez e fidelidade visual dependem
de validação no aparelho.
