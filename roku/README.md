# ReiAnix TV — Roku (experimental 0.1)

Aplicativo independente em BrightScript e SceneGraph. Não instala nem modifica
o ReiAnix Android. Requer uma Roku com modo desenvolvedor. A interface é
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

## Biblioteca

- Pendrive/HD: coloque os episódios em pastas por anime. Em Início, escolha
  Atualizar pendrive / HD. Só modelos com armazenamento USB podem usar esta fonte.
- Wi-Fi: compartilhe apenas uma pasta de animes, usando o utilitário abaixo.
- Detalhes: selecionar anime, adicionar favorito, consultar metadados e escolher
  episódio. As consultas a Kitsu ou AniList são manuais e enviam apenas o nome
  selecionado; não enviam arquivos ou caminhos. Conferir termos e autorização
  dos provedores antes de publicar. As capas consultadas são temporárias.
- Favoritos, posição de reprodução e tema ficam no registro local da Roku.
  A biblioteca precisa ser carregada novamente após abrir o aplicativo.
  A seção Continuar é reconstruída a partir dos vídeos atualmente disponíveis.

## Compartilhar do Android sem alterar o ReiAnix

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
protege contra interceptação por terceiros na rede. A ferramenta não permite
upload, exclusão, comandos remotos nem navegação fora da pasta selecionada.
Arquivos são lidos em partes, com suporte a Range/HEAD para busca de vídeo.

## Limitações e testes

- MP4/M4V/MOV/MKV são candidatos a reprodução; codecs dependem do hardware.
  Sem libmpv, FFmpeg, transcodificação ou renderização ASS avançada.
- Varredura limitada a 2.000 vídeos e USB a 12 níveis de profundidade.
- Metadados são resultados de busca, não identificação garantida de títulos.
- A compatibilidade real com USB, codecs, rede e controle remoto deve ser
  validada num Roku físico. O compilador estático e os testes Python não
  substituem esse teste.
- Sem sincronização do banco de dados do Android ou da conta AniList.
- Não há publicação automática na loja.

## Compilar

```sh
python -m pip install Pillow==11.3.0
python roku/tools/package.py
python -m unittest discover -s roku/tools -p 'test_*.py'
```

O empacotador reutiliza a arte de lançamento existente do ReiAnix; o ZIP
resultante tem manifest, source, components e images na raiz.
