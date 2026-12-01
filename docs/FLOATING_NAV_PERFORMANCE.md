# Otimização da barra inferior flutuante

A versão de produção usa o modo LIGHT, com comparação de renderização desabilitada. A barra mantém as dimensões, margens, cores, opacidade, tipografia, ícones, destaque selecionado, gestos e comportamento de expansão/colapso do modo leve. Nenhuma mudança em imagens, catálogo, navegação ou player.

- A expansão é observada no escopo da barra, não no shell/Scaffold/NavHost; o scroll só publica uma mudança quando efetivamente cruza o limiar e muda o estado.
- O relógio da animação do indicador fica em escopo separado, com coordenada float primitiva observada no desenho, sem alocar frames elásticos completos no modo LIGHT. Não roda quando o indicador está em repouso; os canais retornam imediatamente se já estiverem no destino.
- Dimensões fixas de 48/64 dp, margens de 58/28 dp e largura máxima 400 dp mantêm a geometria do modo leve, sem os modificadores de layout interpolado da comparação original.
- O indicador usa dois round-rects com geometria, cores e Stroke cacheados em vez de reconstruir Path em cada frame. Um display list de ícones e textos é separado do desenho animado, sem alpha de grupo, blur ou composição offscreen forçada.
- Os próprios tabs visuais passam a ser os únicos alvos acessíveis de toque/teclado; preservam semântica selecionada, tags de benchmark, RTL, labels localizadas, pointerInput e roteamento existentes. A camada separada continua somente na comparação ORIGINAL.
- HazeState só é criado quando a comparação ORIGINAL realmente usa blur. O callback de navegação é estável para o NavController.

A main consultada contém os estilos clássico e flutuante; nenhum estilo foi criado ou removido. A comparação de desenvolvimento permanece disponível no código, desativada por padrão. Validação é estática: não foram executados build, CI, testes ou benchmark. Validar no aparelho scroll/fling, gestos de arraste e toque rápido, seleção por acessibilidade/teclado, RTL, mudança de tema/idioma, fontes e densidades compactas. Ganhos de FPS dependem de medição física; não há garantia de zero lag.
