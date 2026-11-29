# Movimento e desempenho do ReiAnix

Escopo: 48 itens selecionados na auditoria do Nuvio. Implementação própria do
ReiAnix, sem incorporação de código do Nuvio. Configurações não teve seus
arquivos nem suas especificações internas de animação alterados.

## Rastreabilidade

- 1–12: canais físicos analíticos, movimento e deformação sincronizados, retorno,
  cor dos ícones, brilho, refração AGSL original com alternativa para Android
  antigo, Haze, relógio por frame e dimensões sincronizadas.
- 14, 15, 19, 26, 29: tokens 150/220 ms, transição compartilhada de pôster 550 ms
  com revelação e desfoque limitado, controles do player 250/200 ms, abertura
  progressiva sem espera artificial.
- 30, 31, 32, 34, 36, 38: Home/Biblioteca/Busca compostas na primeira visita e
  retidas; apenas o painel visível é medido/posicionado. As abas ocultas ficam
  no lifecycle CREATED, com observações de tela suspensas. Configurações permanece
  no NavHost original e mantém suas especificações de animação e estado salvo.
- 39, 40, 41, 44, 48: publicação por identidade de anime, projeções de catálogo
  fora da thread principal, agrupamento limitado de sinais sem perda de IDs,
  primeiro resultado publicado sem espera artificial. Home monta o banner e
  conteúdo prioritário antes das projeções derivadas pesadas.
- 49–53: preservar chaves estáveis, lazy lists/grids, Coil compartilhado,
  cache persistente e deduplicação existente. Não alterar paralelismo dos
  downloads/decodes de capas e thumbnails nem cancelar downloads por rolagem.
- 54, 55: pincéis de shimmer reutilizados no draw cache, análise do banner em
  uma via de CPU separada, chave de cache por fonte/revisão.
- 58, 59, 60: coletor real no módulo macrobenchmark existente; regras finais
  dependem de uma execução física autorizada. Não há regras de perfil inventadas.
- 61, 62, 64: aproveitar SQLite e cache existentes; projeção das seções da Home
  separada; tarefas não essenciais da Application fora da inicialização visual.
  Migração e validação da base permanecem obrigatórias antes de acesso ao catálogo.
- 65: R8 e resource shrinking já habilitados no release oficial, preservados.
- 66, 67, 69, 70, 71, 72: tokens e física separados, processamento fora da UI,
  controlador de elemento compartilhado, preservação do state holder de Settings
  existente e novos testes de física e retenção de abas.

## Baseline e Startup Profiles (58–60)

O gerador está em `android/macrobenchmark/src/main/kotlin/com/reianix/macrobenchmark/ReiAnixProfileGenerator.kt`.
Somente aparelho físico autorizado, com a biblioteca local configurada e
interface em Português (Brasil). Use o mesmo ambiente Android/Gradle do
benchmark existente. A execução manual é:

```sh
gradle -p android :macrobenchmark:connectedBenchmarkAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.reianix.macrobenchmark.ReiAnixProfileGenerator
```

O teste startup coleta as regras do trajeto de abertura; libraryAndNavigation
coleta rolagem, abrir/voltar de detalhes e troca de abas. O AndroidX Benchmark
gera os arquivos de regras na saída adicional de instrumentação.
Após coletar e validar, reunir as regras baseline dos dois trajetos no
`android/app/src/main/baseline-prof.txt` e as regras startup somente do teste
startup em `android/app/src/main/startup-prof.txt`. Não duplicar regras; não
substituir por padrões genéricos. O AGP usa os arquivos no release com R8
habilitado. O ProfileInstaller de release só é incluído quando houver um perfil
baseline real. Não foi adicionado workflow de emulador ou de perfil.

## Validação necessária

A revisão desta PR foi de código; não foram executados builds, testes ou
coleta de perfis. Não é possível garantir identidade visual ou ganho de FPS
sem testar no aparelho. Confirmar principalmente a primeira abertura,
navegação rápida entre abas, idioma RTL, retenção de rolagem, acesso a
Configurações, gesto de retorno, player/PiP e os animes com capas ainda baixando.
O mecanismo de preservação das abas foi aplicado a Home, Biblioteca e Busca;
Settings conserva a arquitetura anterior de estado salvo.
