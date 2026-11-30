# Otimização da Biblioteca e Home — auditoria de 20 técnicas

Escopo: implementação original sobre a main. Sem streaming, alteração de layout, velocidade/configuração do pipeline de capas ou thumbnails, workflows ou novas dependências de produção. O modo Tudo permanece. Os valores de raio, cor e opacidade da barra permanecem; a amostragem adaptativa do Haze pode produzir pequena diferença visual.

| Nº | Técnica | Situação nesta PR |
|---|---|---|
| 1 | Modelos leves da Biblioteca | Projeção exclusiva de cards, sem árvore de episódios no estado observado pela grade. O catálogo canônico detalhado continua necessário aos consumidores existentes. |
| 2 | Remover subcomposição repetida | Resolução de dimensões uma vez na grade e passagem do tamanho em pixels aos posters; fallback anterior nos casos sem dimensões conhecidas. |
| 3 | Atualizações por ID | Metadados, favoritos, listas, notas, tags, pin e consumo usam IDs afetados; fallback integral para mudanças de ordenação/identidade e invalidações desconhecidas. |
| 4 | Cache direcional | Janela Compose conservadora, 20% à frente e 15% atrás, usando as regras nativas. Nenhum cancelamento adicional da fila de artwork. |
| 5 | Recomposições | Estado dedicado aos campos renderizados pelo card, distinctUntilChanged e projeção fora de Main. |
| 6 | Identidade de objetos | Reaproveita objetos inalterados em patches e após projeção integral idêntica. |
| 7 | Paginação leve | Parcial: consultas de listagem leem IDs, grade observa cartões leves. O catálogo detalhado ainda é materializado para Home, pesquisa, scanner e thumbnails; uma carga de detalhes totalmente sob demanda exigiria mudança maior e validação. |
| 8 | Observação da rolagem | Emitir somente quando o limiar de paginação passa a ser elegível ou o total muda. |
| 9 | Home fora da interface | Projeção de seções aquecida no worker do ViewModel, mantendo ordenação e conteúdo. |
| 10 | Validação de arquivos | Cache limitado apenas de resultados positivos, por revisão de tamanho e mtime. Arquivos inexistentes ou inválidos não são negativamente cacheados. |
| 11 | Modelos tipados | Projeção SQLite direta em tipos Kotlin, preservando conversões de estado e caminhos de artwork. |
| 12 | Índices em memória | Mapa de anime por ID e lookup de episódio por anime. |
| 13 | Resumos incrementais SQL | Parcial: reutilização de resumos por instância e agregações agrupadas por anime para ordenação. Sem tabela materializada ou triggers: o contrato v29 não foi alterado. |
| 14 | Consultas SQLite | Seleção de IDs sem texto desnecessário; agregações SQL por anime e preservação de desempates. EXPLAIN QUERY PLAN e índices adicionais exigem medição do banco real. |
| 15 | Conexões | Cache de até dois leitores ociosos independentes, por caminho e assinatura do arquivo. Escrita, migração e backup/restauração esvaziam o cache; sem alteração de journal ou schema. |
| 16 | Prioridade de processamento | Parcial: cálculos de catálogo e Home fora de Main e análise decorativa de banner com paralelismo limitado. Não altera prioridade/concorrência do download ou geração de thumbnails. |
| 17 | Haze | InputScale.Auto na versão existente, preservando os parâmetros de estilo. Precisa de conferência visual. |
| 18 | Camadas | Remove camadas de transform/alpha de cards em repouso; cache do shader do shimmer e borda. |
| 19 | Atividade visual | Impede trabalho de rolagem e preview em rotas inativas; carousel não reinicia por alterações de metadados sem mudar IDs. |
| 20 | Baseline Profile | Preparação: coletor manual no módulo macrobenchmark já existente. Nenhum perfil fictício e nenhuma execução/automação. O perfil do aplicativo só poderá ser incorporado após coleta no aparelho autorizado. |

## Aceitação

Não se declara 100% sem lag ou desempenho medido. Validar na versão release, em dispositivo físico, rolagem nos dois sentidos, biblioteca Tudo, filtros e ordenações, abertura/retorno de Detalhes, publicação de capas e thumbnails, backup/restauração e troca das quatro abas. Confirmar integridade de todos os posters, dimensões e fallback. Comparar tempos de frame P95/P99, jank, GC e tempo de primeiras imagens com a main; nenhuma coleta iniciada nesta PR.

## Baseline Profile

O coletor adicionado em `android/macrobenchmark` usa o módulo de benchmark existente. Em um ambiente Android autorizado com biblioteca populada, onboarding concluído e idioma pt-BR, execute manualmente apenas `ReiAnixProfileGenerator` quando solicitado. Copiar as regras realmente coletadas para o local descrito pela documentação oficial: https://developer.android.com/topic/performance/baselineprofiles/manually-create-measure . Não há arquivo de perfil gerado nem workflow automatizado.
