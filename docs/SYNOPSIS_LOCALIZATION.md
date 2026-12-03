# Idioma das sinopses

A tela de detalhes local e a tela de detalhes do AniList reutilizam a preferência existente `ReiAnixAppLocales.selected(context)` (30 idiomas). Nenhum seletor, SDK de tradução adicional ou alteração de player/legendas é introduzido. A tradução de textos dinâmicos continua sendo feita pelo MyMemory, enquanto as strings da interface permanecem nos recursos Android.

- Mantém o texto original de metadados e as descrições manuais. Não modifica o SQLite a cada mudança de idioma.
- Reutiliza traduções portuguesas válidas já persistidas e o cache legado; a chave inclui o conteúdo original e os idiomas de origem/destino.
- Traduz somente quando os detalhes estão visíveis, em IO, respeitando a cota conservadora de 5.000 bytes em 24 h e o limite de 480 bytes UTF-8 por consulta. Prefere limites de frase ou palavra.
- Mantém a sinopse original quando não há tradução. Resultados incompletos, erros ou respostas inválidas não são registrados como traduções válidas. Uma falha tem nova tentativa após o intervalo de backoff enquanto a tela permanece aberta.
- Não solicita tradução durante a sincronização de metadados/capas. Nenhuma nova dependência ou integração TMDB foi introduzida.
- A identificação de origem é heurística; para descrições remotas não classificadas utiliza inglês como tentativa. Idiomas e disponibilidade reais dependem do MyMemory; esta mudança não garante cobertura ou qualidade de tradução do serviço.
