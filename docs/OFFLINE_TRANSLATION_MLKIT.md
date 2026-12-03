# Traduções locais (ML Kit)

ReiAnix usa ML Kit Translation 17.0.3 e Language Identification 17.0.6 para tradução local em smartphones e tablets. O idioma selecionado é o destino; códigos ISO-639/BCP-47 das faixas são mapeados e idiomas desconhecidos podem ser identificados no dispositivo. A configuração de legendas desativadas continua válida. Modelos são baixados automaticamente, inclusive em conexão móvel, e reaproveitados por sinopses e legendas. O cache de texto fica em cacheDir e é descartável/limitado a aproximadamente 24 MiB e 12.000 entradas. Os modelos geridos pelo ML Kit ficam no armazenamento do aplicativo. Não há chamada de tradução de texto para MyMemory no fluxo de produção; o leitor legado de traduções permanece para preservar compatibilidade.

## Limites de implementação

- Sinopses: texto de origem remoto separado do texto persistido; tradução apenas ao abrir detalhes; preserva descrições manuais e não bloqueia a biblioteca.
- Media3: substituição somente das cues textuais ativas, verificando identidade, faixa, idioma, geração e tempo. Cues em bitmap e ASS renderizado exclusivamente pela sobreposição nativa libass permanecem originais quando não há texto exposto pelo motor.
- MPV: propriedade sub-text, inclusive ASS/SSA quando o MPV expõe texto; a legenda nativa permanece visível até a tradução correspondente. A versão traduzida usa o layout de legendas textuais do player; efeitos tipográficos avançados do ASS não são reproduzidos integralmente.
- Pré-cache: arquivo externo SRT/VTT/ASS/SSA autorizado (até 2 MiB, 2.000 textos distintos), ou amostra limitada de faixa embutida acessível via MediaExtractor. O Android pode não expor legendas de todos os contêineres. Nesses casos a tradução ocorre quando a legenda aparece, não antecipadamente. Texto que não é traduzido antes de sua janela de exibição mantém o original, sem atrasar o vídeo. Não há OCR nem tradução de legendas gráficas.
- Atribuição textual visível junto aos resultados e avisos no app. Antes de distribuição, conferir o requisito de selo gráfico oficial e disponibilizar o selo sem modificações (https://cloud.google.com/translate/attribution). A obtenção do arquivo oficial não foi possível no ambiente desta alteração.
- A declaração de segurança de dados da Play Console deve refletir as métricas do SDK. O tamanho efetivo do APK, o download dos modelos, o desempenho e a sincronização ainda precisam ser medidos em build/dispositivo.

Nenhum workflow ou emulador novo; testes unitários preparados para execução manual.
