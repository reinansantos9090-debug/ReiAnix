# Renderização leve — validação física

Os testes manuais da PR #537 apontaram melhora sem efeitos de card (C) e sem a barra inteira (E), mas não ao retirar somente as imagens (B), blur (D) ou fundo (F). Não há medições numéricas de frame timing. Esta PR trabalha sobre a main da #535 e não inclui a #536 ou a #537.

## Alterações
- Home/Biblioteca: remove inclinação e camada de opacidade em repouso dos cards compartilhados. O modo Otimizado restaura a borda fina e o brilho superior estático, dentro do recorte existente, com desenho em cache limitado aos 24% superiores para o brilho. No modo Otimizado, mantém um único recorte arredondado nos quatro cantos do pôster, sem recorte arredondado no Card externo. O modo sem recortes reproduz o controle C. Mantém medidas, pedidos Coil, cache, badges, progresso, toque, prévia por toque longo e transições.
- Barra flutuante: uma única fileira de ícones e textos, indicador simples desenhado atrás, sem máscaras duplicadas, captura Haze, sombra ou camadas gráficas extras no caminho leve. Mantém navegação por toque/arraste, ícones, rótulos, cores de seleção, acessibilidade, RTL e espaço reservado. O indicador conserva animação de posição, mas sem elasticidade/reflexo. A expansão/recolhimento de rótulos passa a ser discreta no limiar de scroll, não uma interpolação de tamanho por frame.
- A aparência da barra fica translúcida sem blur real; os cards mantêm o brilho superior e a borda fina no modo Otimizado, sem inclinação. Os modos sem recortes e C+E mantêm os efeitos decorativos desativados. O original permanece disponível como referência temporária.
- Sem alteração de Coil, SQLite, tamanho de decode, política de capas, serviços de thumbnails, wallpaper, ou dependências.

## Reativar a ferramenta de comparação

A ferramenta fica desativada por padrão, com o modo Otimizado preservado. Para testar novamente, altere `ReiAnixRenderPerformance.COMPARISON_ENABLED` de `false` para `true` em `ui/diagnostics/ReiAnixRenderPerformance.kt` e gere um APK de desenvolvimento. Após os testes, retorne a flag para `false`. Nenhum modo de comparação pode ser selecionado enquanto a flag estiver desativada.

## Testar no aparelho
Instalar o APK desta PR sem mesclar. Configurações > Comparar renderização. Padrão Otimizado. Comparar Original, Otimizado, Otimizado sem recortes e C+E sem barra na mesma tela e com imagens reais. Repetir a mesma rolagem de ida/volta no catálogo quieto, com mesmo tamanho de capas, tema, taxa de atualização e HWUI. Voltar do Android recupera a barra no modo C+E. Reiniciar o processo restaura o modo otimizado. O modo original mantém a geometria e renderização anteriores.

Se a barra leve e os cards arredondados ainda causarem picos, compare o modo sem recortes e a combinação sem barra: isso separa o recorte restante do custo residual da navegação. Não há garantia de ganho antes do teste. Não adicionar infraestrutura de emulador nem disparar testes manuais.

## Capas simples por padrão

A preferência persistida `appearance.poster_depth` (false por padrão, em Geral > Home e Biblioteca) restaura opcionalmente a borda de 0,7 dp e o brilho estático superior existente, sem reintroduzir inclinação, sombras ou camadas animadas. O modo leve passa a valer em todos os destinos que usam o card compartilhado; a comparação original permanece atrás da flag de desenvolvimento. O card leve usa uma Column com o mesmo fundo e conteúdo, em vez de um Material Card/Surface com recorte externo e uma Column aninhada. Mantém o único recorte arredondado da imagem, sem mudar dimensões, espaçamentos, semântica, feedback de toque, indicadores, menu por pressão longa e transição selecionada. A fonte de interação é criada sob demanda no caminho leve. Remove o shimmer de arte local/remota, mantendo o fundo estático, fallback e placeholder de cache; thumbnails não tinham shimmer. Memoriza dimensões exatas por restrições/densidade/limite, sem reduzir resolução, atrasar requisições ou mudar as chaves de cache. Mantém o processamento de banners e os serviços de download/thumbnail intactos. Nenhuma mudança na barra inferior.

Validar manualmente a rolagem antes/depois com as capas carregadas e durante novos carregamentos, liga/desliga persistente da preferência, quatro cantos, badges, zoom por pressão longa, retorno de Detalhes e diferentes tamanhos/orientações. Sem medições físicas ainda; build e CI não acompanhados.

## Efeito somente enquanto a capa estiver vazia

A preferência `appearance.poster_depth` fica ligada por padrão para valores ausentes, sem sobrescrever escolhas explícitas já persistidas. No caminho leve, a borda de 0,7 dp em degradê e o brilho superior estático são desenhados exclusivamente no placeholder: sem fonte, aguardando decode ou após falha final. Ao receber uma imagem do Coil (inclusive placeholder de cache), o efeito desaparece. Não há shimmer, relógio de animação nem callback por frame. O recorte compartilhado dos pôsteres recupera o contorno da PR #524 (build #9795, commit 918166e55): 12 dp nos cantos superiores e 8 dp nos inferiores, em um único recorte, sem restaurar o Card externo ou seus efeitos. A decoração usa o mesmo formato; banners e thumbnails mantêm seus próprios recortes. Não se altera a fila de downloads, cache, resolução, fallback, thumbnails, barras ou zoom. O modo FLAT de diagnóstico continua sem efeitos. Validar no aparelho as transições de cache, carregamento, ausência, falha, fallback e sucesso. Nenhum build/teste executado.
