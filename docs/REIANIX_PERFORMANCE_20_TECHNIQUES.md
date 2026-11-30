# Otimização da Biblioteca e Home — auditoria de 20 técnicas

Escopo: implementação original sobre a main. Sem streaming, alteração de layout, velocidade/configuração do pipeline de capas ou thumbnails, workflows de build existentes; ProfileInstaller passa a integrar a variante de produção para instalar perfis reais. O modo Tudo permanece. Os valores de raio, cor e opacidade da barra permanecem; a amostragem adaptativa do Haze pode produzir pequena diferença visual.

| Nº | Técnica | Situação nesta PR |
|---|---|---|
| 1 | Modelos leves da Biblioteca | Projeção exclusiva de cards, sem árvore de episódios no estado observado pela grade. O catálogo canônico detalhado continua necessário aos consumidores existentes. |
| 2 | Remover subcomposição repetida | Resolução de dimensões uma vez na grade e passagem do tamanho em pixels aos posters; fallback anterior nos casos sem dimensões conhecidas. |
| 3 | Atualizações por ID | Metadados, favoritos, listas, notas, tags, pin e consumo usam IDs afetados; fallback integral para mudanças de ordenação/identidade e invalidações desconhecidas. |
| 4 | Cache direcional | Janela Compose conservadora, 20% à frente e 15% atrás, usando as regras nativas. Nenhum cancelamento adicional da fila de artwork. |
| 5 | Recomposições | Estado dedicado aos campos renderizados pelo card, distinctUntilChanged e projeção fora de Main. |
| 6 | Identidade de objetos | Reaproveita objetos inalterados em patches e após projeção integral idêntica. |
| 7 | Paginação leve | Janela SQL independente da projeção detalhada global: lê e projeta somente IDs solicitados quando os modelos canônicos ainda não estão disponíveis. Tudo continua sem limite, com lotes automáticos de 36. O catálogo completo é carregado separadamente para Home, pesquisa e scanner de thumbnails. |
| 8 | Observação da rolagem | Emitir somente quando o limiar de paginação passa a ser elegível ou o total muda. |
| 9 | Home fora da interface | Projeção de seções aquecida no worker do ViewModel, mantendo ordenação e conteúdo. |
| 10 | Validação de arquivos | Cache limitado apenas de resultados positivos, por revisão de tamanho e mtime. Arquivos inexistentes ou inválidos não são negativamente cacheados. |
| 11 | Modelos tipados | Projeção SQLite direta em tipos Kotlin, preservando conversões de estado e caminhos de artwork. |
| 12 | Índices em memória | Mapa de anime por ID e lookup de episódio por anime. |
| 13 | Resumos incrementais SQL | Parcial: agregações SQL agrupadas e resumos incrementais em memória por identidade imutável, incluindo Home e Continuar assistindo. Seleção global de Continuar assistindo limitada aos 12 melhores por fila de prioridade, sem ordenar a lista integral a cada publicação. Contagens globais atualizadas por delta de IDs modificados. Tabela SQL materializada/gatilhos não implementados: contrato v29 rejeita gatilhos adicionais; não foi enfraquecido. |
| 14 | Consultas SQLite | Seleção de IDs, agregações e buscas de artwork usando PK com comparação textual exata. Teste de EXPLAIN QUERY PLAN preparado para confirmar o acesso indexado sem adicionar índices incompatíveis. Não executado. |
| 15 | Conexões | Cache de até dois leitores ociosos independentes, por caminho e assinatura do arquivo. Escrita, migração e backup/restauração esvaziam o cache; sem alteração de journal ou schema. |
| 16 | Prioridade de processamento | Filas separadas e limitadas para catálogo/páginas, análise decorativa em executor de prioridade Android BACKGROUND. Download e geração de thumbnails conservam seus dispatchers e paralelismo. |
| 17 | Haze | InputScale.Auto na versão existente, preservando os parâmetros de estilo. Precisa de conferência visual. |
| 18 | Camadas | Remove camadas de transform/alpha de cards em repouso; cache do shader do shimmer e borda. |
| 19 | Atividade visual | Impede trabalho de rolagem e preview em rotas inativas; carousel não reinicia por alterações de metadados sem mudar IDs. |
| 20 | Baseline Profile | Coletor e workflow manual (também habilitado na PR 532) para emulador descartável, com catálogo sintético de 120 animes. ProfileInstaller preparado. Perfil ainda não coletado nem incorporado; a execução da PR gera um artefato para revisão, sem commit automático. |

## Aceitação

Não se declara 100% sem lag ou desempenho medido. Validar na versão release, em dispositivo físico, rolagem nos dois sentidos, biblioteca Tudo, filtros e ordenações, abertura/retorno de Detalhes, publicação de capas e thumbnails, backup/restauração e troca das quatro abas. Confirmar integridade de todos os posters, dimensões e fallback. Comparar tempos de frame P95/P99, jank, GC e tempo de primeiras imagens com a main; nenhuma coleta iniciada nesta PR.

## Baseline Profile

Workflow: `.github/workflows/reianix_baseline_profile.yml`. A PR 532 pode iniciar a coleta por sincronização de arquivos do coletor; a interface Actions para disparo manual exige o workflow na branch padrão. O gerador sintético é executado via heredoc do shell, sem arquivo Python no repositório, preservando a verificação de integridade do APK. Não altera os workflows existentes nem a assinatura ou ABI do release. Utiliza emulador descartável, dados fictícios e a variante benchmark sem minificação, exclusivamente para coleta de regras de código. Não inclui dados da biblioteca do usuário.

Após execução bem-sucedida, baixar o artefato reianix-baseline-profile e revisar as regras coletadas. Incorporar baseline-prof.txt em android/app/src/main/baseline-prof.txt (e startup-prof.txt, se produzido, em android/app/src/main/startup-prof.txt). As regras são compiladas pelo AGP para o APK/AAB, com ProfileInstaller para os dispositivos compatíveis. A coleta depende de execução bem-sucedida do workflow; não se declara o perfil ativo nesta PR sem regras reais incorporadas. Referência: https://developer.android.com/topic/performance/baselineprofiles/manually-create-measure .

## Limites restantes

A janela da Biblioteca independe do catálogo completo; a carga inteiramente sob demanda para os demais consumidores e o cache materializado incremental dentro do SQLite ainda requerem uma alteração coordenada de arquitetura e contrato. Foram preservados o catálogo canônico e os consumidores de thumbnails, scanner e pesquisa. Nenhuma medição em aparelho físico foi realizada. O uso dos índices existentes foi melhorado; não há garantia de 100% sem lag.
