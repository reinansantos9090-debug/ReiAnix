# Auditoria de portabilidade: Android → Roku

Base Android: c0b7c4929fc3fb7968943fa17339b4ff8e6f31d4.

Não é uma cópia do Kotlin. O Roku usa BrightScript/SceneGraph e Video nativo.
O port mantém o domínio de mídia local, o menu e as prioridades de navegação
do Android. As telas, persistência e player precisam de implementação própria.

| Área original (Android) | Implementação Roku 0.7 | Lacuna / restrição |
|---|---|---|
| ui/home/ReiAnixHomeSections.kt | Home com fileiras: continuar, adicionados, favoritos, histórico, nota, disponíveis | fileiras adicionais de gêneros, filmes e em lançamento; recomendações locais por gênero; destaque com banner e descrição conforme o item focado |
| ui/library/ReiAnixLibraryFilters.kt | grade, busca local, estados, ordenação A–Z/nota/recentes/episódios, fixados | filtros compostos e paginação de 120; busca de metadados por associação, não catálogo remoto |
| data/media/MediaFilenameParser.kt | pastas, temporada, SxxExx e episódios numéricos, ordenação natural | heurísticas avançadas, especiais, filmes e identificação editável, pastas genéricas e especiais; heurísticas complexas ainda parciais |
| ui/details/ReiAnixDetails.kt | detalhes, capa/banner, nota, sinopse, gêneros, temporadas, episódio, favorito, pin, tags, notas | personagens AniList, recomendações locais e edição de episódios adicionados; extras pendentes |
| ui/collections | listas próprias, adicionar/remover, exclusão confirmada, estados | ordenação e renomeação implementadas; sincronização pendente |
| ui/profile | resumo de biblioteca e assistidos | nome e jornada simplificada adicionados; avatar e papel de parede usando a biblioteca, molduras disponíveis; edição de imagem não implementada |
| data/artwork | capas/banners de arquivos locais, consulta manual, cache de referências persistentes | cachefs limitado para sidecars locais da fonte Wi-Fi, sujeito à remoção pelo Roku OS; sem download em massa de arte externa |
| data/anilist + Kitsu | busca manual com capa, banner e sinopse; ano/nota e gêneros AniList | seleção manual entre candidatos implementada; tradução de sinopse sob confirmação via MyMemory; conta e integração remota pendentes |
| data/sqlite | estado local compacto no Registry | SQLite não está disponível; histórico/cache antigos podem ser descartados para respeitar o limite do Roku |
| player + libmpv/Media3 | Video nativo, controles de reprodução, retomada, maratona, legendas SRT HTTP | marcadores de cenas por tempo (sem captura), SRT externo USB/Wi-Fi; sem motores Android, ASS avançado, PIP, velocidade arbitrária ou captura/preview próprios |
| ui/settings | fontes, tema, tamanho de pôster, interface PT-BR, limpeza, preferências do player | backup/importação via servidor local opt-in e quatro cores de destaque adicionados; sem configuração de idiomas na Roku por decisão do usuário; diagnóstico de catálogo |
| player/tv/ReiAnixTvMediaServer.kt | utilitário separado compartilhando pasta via HTTP privado com Range | servidor de biblioteca Android separado, descoberta UDP, pareamento e catálogo SQLite; progresso e favoritos sincronizados; Termux opcional |
| SAF/MediaStore | USB e catálogo HTTP local somados | SAF, permissões Android e exclusão de mídia USB não disponíveis no Roku |

## Arquitetura
- Catalog.brs: agregação e índices de catálogo, filtros, seções e ordenação.
- Presentation.brs: apresentação de biblioteca e detalhes, componentes de TV.
- Settings.brs: páginas de opções e preferências.
- Playback.brs: ciclo do player e histórico.
- LibraryTask: operações de rede, arquivos e armazenamento fora da thread de UI.
- share.py: catálogo local limitado a pasta explícita; arquivos e sidecars somente leitura.

## Validação necessária em hardware
- Inicialização, controle remoto, foco nas grades e fileiras, alternância de tema.
- USB com 2 temporadas, nomes fora de ordem, capas e banners; remoção da fonte.
- Wi-Fi com/sem senha válida, MP4, MKV e Range, SRT externo, fonte offline.
- Voltar do player, marcar assistido, retomar, maratona, trocar episódio.
- Persistência após reiniciar, registros grandes, listas e busca.
- Teste em modelos Roku HD/FHD/4K e versões do sistema distintas.
- Verificar termos e autorização AniList/Kitsu antes de publicar.

Limites documentados: https://developer.roku.com/dev/docs/roregistry ,
https://developer.roku.com/dev/docs/file-system ,
https://developer.roku.com/dev/docs/content-metadata ,
https://developer.roku.com/dev/docs/closed-caption .
Não considerar a paridade concluída até validar e implementar as lacunas aplicáveis.
