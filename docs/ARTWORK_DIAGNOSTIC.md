# Diagnóstico temporário de capas (A–E)

PR exclusivamente de diagnóstico, não mesclar. Base main 016b85c.
Configurações → Diagnóstico de capas. Selecione o modo antes de iniciar a carga; aguarde as operações do modo anterior. O estado não é persistido e reiniciar o processo restaura A.

| Modo | Alteração isolada |
| --- | --- |
| A | Referência da main, sem mudanças intencionais de pipeline. |
| B | Não desenha os pôsteres em ReiAnixLocalArtwork; mantém Coil, callbacks, layout, cache e materialização. Não elimina o custo de decodificação; isola principalmente desenho/upload de textura. |
| C | Um permit compartilhado pelo caminho normal de materialização e pelo interceptor remoto de Coil. A operação Coil inclui cache/decodificação; o escritor libera ao completar a transferência. Não abrange chamadas de reparo explícito nem operações anteriores à seleção. |
| D | Dispatcher Default compartilhado de paralelismo 1 para a validação de bytes recém-baixados e decodificação/transformação de pôsteres do Coil. O restante da validação/persistência conserva o fluxo original. Não muda tamanho, qualidade ou chaves. |
| E | Janela de 150 ms para acumular IDs antes da projeção de artwork, preservando eventos e o enfileiramento imediato de thumbnails. Não atrasa intencionalmente lotes que já contêm episódios. |

## Como testar

1. Mantenha o mesmo aparelho, biblioteca, rede, tamanho de pôster e barra inferior. Ative o monitor FPS/CPU/GPU do aparelho.
2. Com o processo aberto, selecione A e use a opção existente Dados e Backup → Limpar cache de capas. Não limpe dados do app. Volte à Biblioteca e repita a mesma rolagem durante a carga. Se o cache ainda contiver capas, registre isso; não compare um teste quente com outro frio.
3. Aguarde terminar. Repita para B, C, D e E com as mesmas condições. B mantém pôsteres invisíveis; selecione A para visualizar o resultado. O modo pode ser alterado sem reiniciar o app; fechar e reabrir o processo redefine A. Não force encerramento durante a comparação.
4. Anote FPS mínimo/engasgos, CPU/GPU, tempo para completar as capas visíveis (B: não observável visualmente), quantidade de capas faltantes. Repita cada modo se houver variação de rede.
5. Volte a A. Só incorporar alterações definitivas após o teste no aparelho. Nenhuma alteração no schema, fontes, dimensões ou workflows.

Validação desta PR: revisão estática das alterações; compilação e teste físico não executados nesta tarefa.
