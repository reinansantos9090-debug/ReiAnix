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
