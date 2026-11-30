# Cards e barra adaptativa — referência Nuvio

Base: ReiAnix main 6ac2e661 (PR #535). Esta PR é independente das #536, #537 e #538.

Referência funcional: NuvioMedia/NuvioMobile cmp-rewrite, commit 322f59447e1df6e18a2c6992ac601a1da946ce40.
Arquivos consultados: ShelfComponents.kt, CardDepthEffect.kt, CardDepthStyleRepository.kt, MainTabsDestination.kt, FloatingNavigationBar.android.kt, GlassBarSurface.kt, GlassBarShader.kt, JellyTabs.kt e JellyDrawing.kt. Nuvio é GPL-3.0; ReiAnix é Apache-2.0. Não foram importados arquivos, shader, recursos ou código GPL, nem alterada a licença. A implementação própria replica as decisões de layout e o comportamento do modo adaptativo por referência funcional, não constitui uma cópia literal nem afirma equivalência pixel a pixel.

## Mudanças
- O card de anime passa a ser uma coluna simples, com um pôster recortado e texto separado. Sem Card externo, brilho decorativo, borda de profundidade ou inclinação em repouso/toque. Nuvio tem profundidade opcional e desativada por padrão. Preservamos o estado normal sem profundidade; não introduzimos um seletor de profundidade.
- Mantidos: proporção e medidas do ReiAnix, pipeline Coil existente, fallbacks, qualidade, cache, posição, acessibilidade, badges, progresso, favoritos, toque, prévia em toque longo e transições. Não altera thumbnails, SQLite ou serviços.
- Barra: captura Haze limitada ao host de navegação, não ao Scaffold. Mantidos modo adaptativo, dimensões, indicador elástico, gestos, cores, rótulos e suporte RTL. A barra não cria sombra externa nem borda extra no indicador. Superfície de vidro própria usa refração de borda via RuntimeShader em Android 13+, com margem para amostragem; fallback usa Haze e borda desenhada em cache. Não é o shader do Nuvio e não exige novas dependências. Não adiciona modo clássico, nem substitui o sistema de navegação.
- Mantido Haze já instalado (1.6.10). Não há migração Coil, SDK ou Gradle.

## Validação física pendente
Compare a mesma biblioteca, cache aquecido, tema, tamanho de card, taxa de atualização e rolagem com HWUI, usando o modo adaptativo do Nuvio. A barra adaptativa do Nuvio também usa máscaras e blur; a refração pode ter custo adicional de GPU. Não há garantia de menor tempo de frame. Testar aparência, toque longo, detalhes/retorno, seleção e arraste na barra, alternância de abas, legibilidade e rolagem. A variante de Android 13+ precisa de teste no aparelho; a de API 31–32 usa fallback. Não foram executados testes ou compilação neste ambiente.
