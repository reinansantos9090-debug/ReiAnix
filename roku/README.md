# ReiAnix TV — Roku (experimental 0.7)

Aplicativo independente em BrightScript e SceneGraph. É distribuído separadamente do APK Android. Requer uma Roku com modo desenvolvedor. A interface é
controlada pelo direcional e OK; Voltar fecha a reprodução ou retorna ao menu.

## Instalar na TV usando o celular

1. Na PR, abra Actions e o job **ReiAnix TV (Roku)**. Baixe o artefato
   **ReiAnix-TV-Roku**, extraia o ZIP externo e guarde o arquivo
   `ReiAnix-TV.zip` intacto.
2. Ative o modo desenvolvedor na Roku: Home 3 vezes, Cima 2 vezes, Direita,
   Esquerda, Direita, Esquerda, Direita. Siga as instruções da TV e crie uma senha.
3. Com celular e TV na mesma rede, abra no navegador o IP exibido pela Roku,
   entre como `rokudev` com a senha criada e envie `ReiAnix-TV.zip`
   no Development Application Installer.
4. Selecione Install. O ZIP é para desenvolvimento, não um pacote assinado da loja.
   A Roku mantém apenas um aplicativo de desenvolvimento por vez.

Referência oficial: https://developer.roku.com/dev/docs/developer-setup

## Biblioteca e interface

- Home por fileiras, biblioteca em grade, navegação pelo controle remoto.
- Pesquisa local por nome, metadados, tags e notas; Organizar por estado,
  gênero e ordenação; listas próprias; Perfil com estatísticas locais.
- USB e Wi-Fi podem coexistir. Reabra a fonte para atualizar a varredura;
  remover a fonte não exclui mídia. A recuperação automática é feita
  quando a fonte anterior está disponível.
- Pastas por anime e subpastas por temporada (por exemplo, `Season 2`).
  Nomes com S02E03 ou E03 são reconhecidos e ordenados; pastas genéricas (Animes, Downloads, Biblioteca) são ignoradas na identificação; especiais são separados.
- Capas locais: `poster.jpg`, `poster.png`, `cover.jpg`, `cover.png`,
  `folder.jpg`. Banner: `banner.jpg`, `banner.png`, `fanart.jpg` ou
  `background.jpg`, na pasta de cada anime.
- Em Detalhes, escolha Kitsu ou AniList e confirme o título retornado.
  A busca envia apenas o nome, nunca os arquivos. Verificar termos dos
  provedores antes de distribuição.
- Favoritos, pin, listas, notas, tags, estados, progresso e metadados
  persistem no registro local. Cache de metadados e histórico mais antigo
  podem ser descartados quando o registro atinge o limite. Os pôsteres remotos são carregados sob demanda. Sidecars de imagem da biblioteca Wi-Fi podem ser armazenados no cachefs; a Roku pode descartar o cache a qualquer momento.
- Interface exclusivamente em português brasileiro, tema claro/escuro e tamanho de pôster. Os idiomas do Android não são alterados.
- Player nativo com retomada, marcação assistido, sequência automática
  opcional e controles Roku. Para legendas SRT via USB/Wi-Fi, use o mesmo nome
  do vídeo com extensão .srt. A seleção de áudio/legenda depende do aparelho.
- O botão * abre opções de contexto (pesquisa, biblioteca, exclusão de
  lista) e, durante o vídeo, os controles de opções do player nativo.

Consulte [PORTABILITY.md](PORTABILITY.md) para o inventário de equivalência
com Android e lacunas. Esta versão ainda não representa paridade total.

## Conexão nativa com ReiAnix Android (0.7)

1. Instale o APK Android e o ZIP Roku desta PR.
2. No celular: Configurações > Compartilhamento com TV; ative.
3. Na Roku: Início ou Pastas e fontes > Conectar celular.
4. No celular: Conectar ao lado da Roku encontrada.
5. Na TV: selecione ReiAnix Android e digite os seis números exibidos no celular.

O servidor fica ativo com notificação e bloqueio de suspensão enquanto habilitado.
Não requer Termux. O primeiro pareamento usa IP local aprovado e código de dois minutos.
O vínculo é salvo nos dois aparelhos; a Roku autentica novamente por desafio HMAC-SHA256 e recebe uma sessão temporária ao reconectar. O HTTP local (inclusive a primeira inscrição) não é criptografado; use somente rede privada confiável. Desativar o compartilhamento encerra a sessão, mas mantém o vínculo; use Desvincular para revogá-lo. Um vínculo antigo requer um novo código uma única vez.
Até 2.000 vídeos locais em formatos suportados, capas/banners do cache do app,
metadados do SQLite, favoritos, histórico e progresso. A TV consulta o estado
a cada 30 segundos quando o player está fechado e envia alterações durante
a reprodução. Para novos arquivos, use Atualizar biblioteca do celular.
Não inclui transcodificação, sincronização de listas personalizadas, notas
ou legendas externas do Android. Teste real de descoberta, reprodução e
sincronização ainda é necessário nos dois aparelhos.

## Compartilhador manual alternativo (Termux)

Nesta versão, o compartilhador é um utilitário Python independente, não um
serviço embutido no APK. No Android, instale o Termux de fonte oficial
(https://termux.dev/), abra e execute:

```sh
pkg update
pkg install python
termux-setup-storage
```

Salve o arquivo `share.py` do artefato em Downloads. Use a pasta real dos seus animes:

```sh
python ~/storage/downloads/share.py ~/storage/shared/Animes
```

O utilitário imprime um endereço http://IP:porta/código. Digite esse endereço
completo em Conectar celular pelo Wi-Fi. Se o IP detectado estiver incorreto,
use `--ip IP_DO_CELULAR`. Mantenha o Termux aberto durante a reprodução.
Ctrl+C encerra o compartilhamento. O código aleatório muda a cada início.

Não use em Wi-Fi público, não encaminhe a porta no roteador. O HTTP local
não é criptografado; o código de acesso restringe as requisições mas não
protege contra interceptação por terceiros na rede. A ferramenta não permite alteração dos vídeos, exclusão, comandos remotos nem navegação fora da pasta selecionada. Backup é opcional e usa uma pasta separada.
Arquivos e sidecars autorizados são lidos em partes, com suporte a Range/HEAD para busca de vídeo.

## Backup e restauração Wi-Fi

Inicie o compartilhador com uma pasta de backup diferente da biblioteca:

```sh
python ~/storage/downloads/share.py ~/storage/shared/Animes --backup-dir ~/storage/shared/ReiAnixBackups
```

Conecte a TV e use Configurações > Dados locais > Exportar backup Wi-Fi.
O arquivo ReiAnix-TV-backup.json guarda configurações e registros locais, não
os vídeos nem o código de conexão. Restaurar substitui o estado atual após
confirmação. O arquivo pode ser copiado manualmente para outro celular.
A pasta USB não é gravável pelo Roku.

Novidades 0.3–0.5: recomendações de animes locais, personagens AniList,
identificação editável de episódios, renomeação/ordenação de listas,
perfil com jornada do colecionador, quatro cores de destaque e tradução
manual de sinopse, destaque na Home, paginação de 120 itens, filtros combinados, nota pessoal, marcadores de cenas por posição, diagnóstico, avatar e papel de parede escolhidos da biblioteca, molduras e cache local de capas e banners. Não inclui sincronização de conta AniList.

## Limitações e testes

- MP4/M4V/MOV/MKV são candidatos a reprodução; codecs dependem do hardware.
  Sem libmpv, FFmpeg, transcodificação ou renderização ASS avançada.
- Varredura limitada a 2.000 vídeos e USB a 12 níveis de profundidade.
- Metadados são resultados de busca manual com confirmação. Tradução de sinopses em inglês para português brasileiro via MyMemory sob confirmação, sujeita à disponibilidade e cotas.
- A compatibilidade real com USB, codecs, rede e controle remoto deve ser
  validada num Roku físico. O compilador estático e os testes Python não
  substituem esse teste.
- Sincronização local de progresso, assistidos e favoritos via servidor Android; sem sincronização de conta AniList.
- Não há publicação automática na loja.

## Compilar

```sh
python -m pip install Pillow==11.3.0
python roku/tools/package.py
python -m unittest discover -s roku/tools -p 'test_*.py'
```

O empacotador reutiliza a arte de lançamento existente do ReiAnix; o ZIP
resultante tem manifest, source, components e images na raiz.

## Roteador Wi-Fi do celular (hotspot)
Ative o Roteador Wi-Fi no Android, conecte a Roku à rede criada e habilite o compartilhamento no ReiAnix. O servidor procura interfaces Wi-Fi locais (inclusive SoftAP sem um Android Network associado), limita clientes à sub-rede privada e restabelece o servidor quando a rede muda. A descoberta usa broadcast e consulta direta ao gateway; não há endereço de hotspot fixo. Após o primeiro código, a TV tenta reconectar automaticamente ao abrir e em verificações periódicas. O compartilhamento não liga os dados móveis nem configura o hotspot por conta própria. A mídia e as capas locais são enviadas diretamente pelo celular à TV, sem upload ou consumo da franquia móvel. Serviços externos de metadados, a própria Roku e outros aplicativos ainda podem acessar a internet. Teste com os dados móveis desligados se o aparelho e a Roku permitirem uma rede sem acesso externo. Não há garantia de funcionamento em fabricantes que ocultam interfaces SoftAP ou bloqueiam comunicação local. O serviço permanece dependente de habilitação explícita no celular. Atualize APK e ZIP juntos.
