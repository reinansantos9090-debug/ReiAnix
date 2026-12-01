# Renderização leve das capas

Restaura a estrutura de card da #553 e o efeito estático da #554 sobre a #573. A preferência appearance.poster_depth é ligada por padrão e respeita valores salvos. Borda em degradê e brilho superior aparecem apenas sem imagem, inclusive após erro terminal, e são removidos quando Coil exibe a imagem ou um placeholder de imagem em memória. Sem shimmer, sem callback por frame para placeholders. O crossfade dos pôsteres já aprovado na #572 é mantido.

Pôsteres usam cantos superiores de 12 dp e inferiores de 8 dp em um único recorte; banners, miniaturas e demais tokens de arte não são alterados. O modo de comparação ORIGINAL continua disponível apenas para desenvolvimento. O modo leve usa Column sem Surface/clip externo, com interação alocada sob demanda e sem sombra externa. As medidas por coluna, cache compartilhado, RGB565 low-RAM, validações, prioridades e decodificação proporcional da #573 permanecem.

Validação: revisão estática durante implementação. Build, testes e CI não acompanhados por instrução do usuário; desempenho e aparência em dispositivo ainda não comprovados.
