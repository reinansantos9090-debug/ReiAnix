# Barra de vidro e auditoria das 28 técnicas do Nuvio

Base: PR #551 (não integrada à main no momento da criação). Referência visual e técnica: NuvioMobile cmp-rewrite, commit 322f59447e1df6e18a2c6992ac601a1da946ce40. Nuvio é GPLv3; ReiAnix Apache-2.0. A refração AGSL foi escrita independentemente, sem transplantar fontes GPL ou alterar a licença. A aparência pretendida inclui vidro desfocado de 24 dp, brilho de borda, separação cromática, indicador elástico, deformação do painel, arraste e expansão suave. Não é uma reprodução pixel a pixel comprovada.

## Técnicas da barra

1. RuntimeShader (API 33+) com refração de cápsula e cromatismo, amostragem adicional somente na borda.
2. RenderEffect nativo em uma camada limitada ao fundo, sem afetar ícones e texto.
3. Shader retido por remember; fallback caso a criação do shader falhe.
4. graphicsLayer isolando transformações e display lists.
5. drawWithCache para geometria, cores, caminhos e bordas.
6. Relógio único existente para física elástica; escopo isolado da #551.
7. Repouso real inclusive com dedo estacionário; wake por input/release.
8. Largura máxima 400 dp, medidas 48–64 dp e margens responsivas existentes.
9. HazeState retido apenas com barra visível; captura limitada ao viewport.
10. Blur 24 dp, ruído zero.
11. Android 13+ refração; Android 12 blur; anteriores vidro translúcido.
12. Limiar acumulado e expansão observada localmente.
A configuração flutuante usa GLASS por padrão, os cards continuam LIGHT. O modo leve de #551 permanece disponível no diagnóstico de desenvolvimento; clássico permanece. O sistema de animações desativadas continua respeitado. Reativar efeitos implica mais trabalho de GPU do que a barra leve; sem medição física não se confirma ganho ou igualdade visual.

## Técnicas do aplicativo: adaptação e estado

13. RootTabHost: preservado NavHost existente, com save/restore de back stacks e descarte de destinos fora da transição. NÃO foi implantado host persistente de todas as abas; fazê-lo exigiria migração dos contratos de back-stack, links, player e shared transitions e validação dedicada.
14. Lifecycle independente: cap CREATED em abas primárias inativas via rememberLifecycleOwner, limitado pelo proprietário do back-stack; entradas ativas mantêm o lifecycle do NavHost. Detalhes/player inalterados.
15. ScreenActivityEffect: comportamento equivalente já existe com LocalReiAnixDestinationActive + LaunchedEffect nos principais fluxos. Mantido; não duplicar efeitos.
16. Isolamento gráfico de abas primárias, foco e semântica das inativas; guard continua protegendo eventos de toque no frame anterior à recomposição.
17. Interrupção de rolagem já existe em Home/Library; Library passa a desabilitar scroll da grade enquanto inativa.
18. Biblioteca por fileiras: LazyVerticalGrid adaptativa já virtualiza linhas e suporta chaves estáveis e animação por card. NÃO convertida para LazyColumn + chunked porque sem benchmark não se comprova benefício e a troca altera estado restaurado e semântica de posição.
19. Chaves estáveis e contentType já existem na biblioteca e Home.
20. SaveableStateHolder: preservação equivalente por NavHost saveState/restoreState e LazyGridState.Saver; não adicionar segundo holder para o mesmo estado.
21. Folga inferior fixa LocalFloatingNavClearance, existente e preservada.
22. Cache de cálculos/projeções e distinctUntilChanged no ViewModel, existente.
23. Coil singleton e chaves de cache de memória/disco, existente.
24. ImageRequest por remember e tamanho de decode, existente; pipeline não alterado.
25. Dispatchers.Default/projectionScope/flowOn já utilizados, preservados.
26. Catálogo local e paginação/preparação inicial existentes; lotes de rede do Nuvio não são transplantados para catálogo SQLite local. Nenhuma limitação de itens ou alteração de velocidade de capa.
27. Deduplicação de projeções por distinctUntilChanged e controles de carregamento existentes. Sem nova fonte de verdade.
28. Baseline Profile: gerador manual existente em android/macrobenchmark e procedimento documentado. Não há perfil coletado de aparelho físico disponível nesta sessão. Não inventar regras ou rodar benchmark/emulador/CI. O perfil binário/textual de produção permanece pendente de coleta física autorizada.

Revisão estática; não se executaram builds, testes, CI, benchmarks nem validação visual. Validar no dispositivo: arraste/tap/RTL, expansão, transições e acessibilidade, rota Details/Player, tema/densidade, API 32/33+, jank e GPU durante fling. A comparação anterior #551 é referência de desempenho; não garantir 0 lag.
