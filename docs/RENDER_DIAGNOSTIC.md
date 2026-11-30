# Diagnóstico manual de renderização (PR temporária)

Não mesclar como otimização de produção. Instale o APK da PR, abra Configurações > Diagnóstico de renderização e selecione um modo. Os controles são temporários, em memória; não modificam os dados, as preferências persistidas nem os arquivos de arte. Ao encerrar o processo, o modo volta a A.

- A: referência da main (PR #535).
- B: desliga pedidos visuais de artwork (pôsteres, banners e miniaturas da Home) e placeholder animado, preservando BoxWithConstraints, dimensões, textos, badges e efeitos dos cards.
- C: mantém imagens e pedidos, desativa borda, recortes de pôster/card, brilho e camadas decorativas do card de anime compartilhado. Mantém textos, status, progresso e interação.
- D: retira hazeSource e hazeEffect; mantém barra, animações e alpha de fundo original do modo com blur (API 31+).
- E: retira a barra inteira, Haze e observador de scroll da barra, mantendo a folga da lista.
- F: desativa desenho do wallpaper e sobreposições de fundo do hero da Home. O texto do hero pode perder contraste no teste.
- G: combina B, C, E e F.

E/G pedem a tela-alvo; a outra aba permanece normal para permitir navegação. Pressione Voltar do Android durante E/G para restaurar A.

Compare a mesma rota, biblioteca, tema, taxa de atualização, posição inicial e gestos com HWUI ativo. Espere o catálogo ficar quieto e faça ida e volta em cada modo, com as mesmas condições de gravação e cache aquecido. Compare o topo da Home separadamente. Observe picos em ms e frames acima da referência. B isola apresentação das imagens e placeholder; C, desenho decorativo; D, blur; E versus D, restante da barra; F, fundo; G, conjunto. B não desliga serviços canônicos de artwork em segundo plano; F não descarrega necessariamente o bitmap do wallpaper. Sem medição física não há ganho de desempenho comprovado. Não foram adicionados testes, dependências nem workflows.
