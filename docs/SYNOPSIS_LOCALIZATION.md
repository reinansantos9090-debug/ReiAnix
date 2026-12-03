# Idioma das sinopses

A tela de detalhes local e a tela de detalhes do AniList reutilizam a preferência existente `ReiAnixAppLocales.selected(context)` (30 idiomas). Nenhum seletor, SDK de tradução adicional ou alteração de player/legendas é introduzido. A tradução de textos dinâmicos continua sendo feita pelo MyMemory, enquanto as strings da interface permanecem nos recursos Android.

- Mantém o texto original de metadados e as descrições manuais. Não modifica o SQLite a cada mudança de idioma.
- Reutiliza traduções portuguesas válidas já persistidas e o cache legado; a chave inclui o conteúdo original e os idiomas de origem/destino.
- Traduz somente quando os detalhes estão visíveis, em IO, respeitando a cota conservadora de 5.000 bytes em 24 h e o limite de 480 bytes UTF-8 por consulta. Prefere limites de frase ou palavra.
- Mantém a sinopse original quando não há tradução. Resultados incompletos, erros ou respostas inválidas não são registrados como traduções válidas. Uma falha tem nova tentativa após o intervalo de backoff enquanto a tela permanece aberta.
- Não solicita tradução durante a sincronização de metadados/capas. Nenhuma nova dependência ou integração TMDB foi introduzida.
- A identificação de origem é heurística; para descrições remotas não classificadas utiliza inglês como tentativa. Idiomas e disponibilidade reais dependem do MyMemory; esta mudança não garante cobertura ou qualidade de tradução do serviço.

## Otimizações de latência e cota

- Cache JSON existente carregado sob demanda e reutilizado em memória, com invalidação por metadados do arquivo e escrita atômica compartilhada. Consulta ao cache antes de iniciar uma tradução.
- Reutilização do OkHttp já presente no APK: pool de conexões, cancelamento real das chamadas HTTP ao sair dos detalhes ou trocar idioma e sem retries automáticos de transporte.
- Cache de progresso por sinopse/idioma: trechos validados sobrevivem a falhas; só os trechos ausentes precisam de nova consulta. Limite de 128 arquivos e 4 MiB; progresso apagado após gravação da tradução completa. O resultado completo continua sujeito à validação.
- Só detalhes visíveis solicitam traduções, e tarefas canceladas deixam de ocupar a fila; os demais fluxos só consultam o cache. Mantém cota e concorrência existentes. A velocidade real depende da rede/MyMemory e ainda não foi medida.
