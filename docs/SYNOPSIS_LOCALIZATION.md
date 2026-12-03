# Idioma das sinopses

As telas de detalhes local e AniList usam a preferência existente de 30 idiomas. Nenhuma tradução de legendas, player ou mudanças na varredura de capas.

1. Reutiliza o original já no idioma escolhido e traduções MyMemory persistidas/cacheadas.
2. Consulta TMDB, se configurado, através de AniMap com correspondência exata e sem adivinhar títulos; exige tradução regional brasileira para pt-BR. Tempo de espera limitado. Cache TMDB de 30 dias.
3. ML Kit traduz no dispositivo (modelos baixados automaticamente sob demanda, inclusive em dados móveis; cerca de 30 MB por idioma). Se demorar mais de seis segundos, MyMemory pode atender em paralelo, respeitando a cota e a pausa do servidor. A primeira tradução válida é exibida, com selo oficial Google apenas para resultados Google.
4. Preserva a sinopse original enquanto não houver tradução; após falha tenta novamente em 45 segundos sem ignorar a cota do MyMemory. Não promete cobertura universal de idiomas ou resultado instantâneo no primeiro download. Descrições manuais não são traduzidas.

## Ativar TMDB
Fornecer uma chave v3 própria via variável REIANIX_TMDB_API_KEY ou propriedade Gradle tmdbApiKey. Sem chave, nenhuma requisição TMDB/AniMap é iniciada por este fluxo. Não versionar a chave: ela fica recuperável no APK, portanto não usar tokens pessoais ou privilegiados. Atribuição no menu Sobre > Licenças.

## Atribuições
O selo Google curto colorido @2x (244x32) foi recuperado sem alteração da cópia documentada em https://github.com/SNURhythm/AsoBMaShow/blob/2213c6fd52bb3c0011d69048e0fb65a4382a4e7a/assets/translation/README.md (origem https://docs.cloud.google.com/static/translate/images/google-translate-attribution.zip). O logo TMDB é a cópia rasterizada documentada em https://github.com/varunsalian/debrify/blob/a8dfae25fc1d5b45ed700baea7e0164ef99f127d/assets/images/tmdb-logo-source.md (origem https://www.themoviedb.org/about/logos-attribution). Os selos são marcas dos respectivos titulares, não código copiado. O download direto do arquivo oficial Google não estava acessível; conferir os ativos contra os originais antes da publicação.
Revisar Data Safety, descrição pública da loja e política de privacidade publicada antes da distribuição. Tradução automática não é perfeita; sem conectividade inicial, cobertura de fonte ou modelos, pode não ser possível traduzir imediatamente.
