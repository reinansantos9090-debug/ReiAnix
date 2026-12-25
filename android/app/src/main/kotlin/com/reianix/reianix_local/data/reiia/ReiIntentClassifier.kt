package com.reianix.reianix_local.data.reiia

import android.app.ActivityManager
import android.content.Context
import android.util.Log
import java.text.Normalizer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.exp
import kotlin.math.ln

/**
 * Classificador de intenção leve do Rei (2026-12-23, equipe fixa):
 * Naive Bayes multinomial em Kotlin puro, sem dependência nova.
 * Dois modelos, mesma matemática:
 * - Embutido: exemplos abaixo (774 frases), treinado preguiçoso na
 *   primeira classificação. É o modelo de partida e o de reserva.
 * - Corpus: asset `reiia/clf-corpus.txt` (20.049.997 bytes crus,
 *   ~3,97 MB deflate no APK; 256.225 frases em seções com peso:
 *   treino-clf-a..j peso 1.0 + corpus combinatório peso 0.1 +
 *   treino [T] Ram peso 1.0 + expansão 20 MB peso 0.05), somado
 *   ao embutido com peso 5.0. [init] treina em background fora da
 *   main thread (256 mil docs levam dezenas de segundos; até lá
 *   vale o embutido) e só troca o modelo ativo quando termina;
 *   até lá, e se o asset falhar, vale o embutido. Pesos medidos em
 *   medicao-clf-5mb.md (peso fracionário exige df/contagens/prior
 *   escalados pelo peso do doc — ver [trainWeighted]).
 *
 * Contrato de segurança (sinal AUXILIAR, nunca substitui regra):
 * - Quem decide continua sendo o [ReiIaBrain] e suas regras. Este
 *   classificador só é consultado onde a regra já respondeu incerto
 *   (rethink) e só sugere uma tentativa canônica re-despachada pelo
 *   fluxo inteiro, com fonte/negação/fechamento validados lá.
 * - Confiança baixa ([ReiIntentResult.isConfident] falso) = as regras
 *   atuais mandam, exatamente como antes desta classe existir.
 * - Frase sem nenhuma feature conhecida (vazia, título solto,
 *   gibberish) devolve OUTRO com confiança 0.0 — nunca um chute.
 * - A confiança é relativa (softmax sobre o score médio ponderado
 *   TF-IDF), calibrada em paráfrases fora do treino: limiar
 *   0.45/margem 0.15 acertou 59/59 seletivos no espelho de calibração.
 *   Não é probabilidade verdadeira; é só o portão de uso.
 *
 * Intenções: recomendacao (pedir sugestão/lista), comunidade
 * (nota/review/fórum/feed/discussão), contexto_continuacao (mais,
 * continua, ordinal, tenta de novo), capacidade (você consegue/pode),
 * factual (episódios/temporadas/autor/sinopse/contas da biblioteca),
 * opiniao (vale a pena/é bom/qual melhor), social (oi/obrigado/
 * conversa), ajuda_app (como usar o ReiAnix), memoria (guarda/lembra/
 * apaga o que sabe de mim), outro (fora do domínio: receita, copa,
 * piada, tradução...). Forma manda sobre tema: "você consegue
 * recomendar?" é capacidade; "mais reviews" é comunidade; "meu bolo
 * de romance" é outro.
 */
enum class ReiIntent(val id: String) {
    RECOMENDACAO("recomendacao"),
    COMUNIDADE("comunidade"),
    CONTEXTO_CONTINUACAO("contexto_continuacao"),
    CAPACIDADE("capacidade"),
    FACTUAL("factual"),
    OPINIAO("opiniao"),
    SOCIAL("social"),
    AJUDA_APP("ajuda_app"),
    MEMORIA("memoria"),
    OUTRO("outro"),
}

data class ReiIntentResult(
    val intent: ReiIntent,
    /** Confiança relativa 0..1 (softmax); 0.0 = nenhuma feature conhecida. */
    val confidence: Double,
    /** confidence menos a segunda intenção; empate não é certeza. */
    val margin: Double,
    /** Distribuição completa, para depuração/teste. */
    val scores: Map<ReiIntent, Double>,
    /** pBB juiz6: fração de tokens conhecidos (unigrama no
     * vocabulário). Sem ela, frase longa fora do domínio com
     * 1-2 palavras conhecidas tinha a mesma confiança da
     * palavra sozinha (score é média só das conhecidas). */
    val coverage: Double = 0.0,
    /** Frente 2 cascata mistura: resultado misturado NB+encoder
     * (só quando o NB estava incerto). A cobertura do NB não barra
     * a mistura — paráfrase fora do vocabulário é o caso do
     * encoder — mas confiança/margem da mistura ainda precisam
     * passar no mesmo portão. Padrão falso = NB puro, como hoje. */
    val viaEncoder: Boolean = false,
) {
    /** Portão de uso como sinal auxiliar; abaixo dele, regras atuais. */
    val isConfident: Boolean
        get() = confidence >=
            (if (ReiExperimentosToggle.ativo()) 0.35
             else ReiIntentClassifier.CONFIDENCE_THRESHOLD) &&
            margin >=
            (if (ReiExperimentosToggle.ativo()) 0.08
             else ReiIntentClassifier.MARGIN_THRESHOLD) &&
            (viaEncoder ||
                coverage >= ReiIntentClassifier.COVERAGE_THRESHOLD)
}

object ReiIntentClassifier {
    const val CONFIDENCE_THRESHOLD = 0.45
    const val MARGIN_THRESHOLD = 0.15
    /** pBB juiz6: cobertura mínima de tokens conhecidos. */
    const val COVERAGE_THRESHOLD = 0.5

    // pBB juiz6: regex de normalize em constantes (não
    // recompila a cada chamada nem 670x no treino).
    private val DIACRITICS = Regex("\\p{Mn}+")
    private val NON_ALNUM = Regex("[^a-z0-9 ]")
    private val ELONGATION = Regex("""(.)\1{2,}""")

    private const val ALPHA = 0.1

    /** Exemplos embutidos por intenção (frases já sem acento, como o
     * Brain normaliza; [classify] também normaliza entrada crua). */
    private val EXAMPLES: Map<ReiIntent, List<String>> by lazy { mapOf(
        ReiIntent.RECOMENDACAO to listOf(
            "me recomenda um anime",
            "recomenda um romance pra mim",
            "manda tres romances de fora",
            "quero um anime de acao",
            "me indica uma comedia boa",
            "sugere algo pra assistir hoje",
            "to afim de ver um drama",
            "quero assistir um anime novo",
            "me passa uma lista de terror",
            "separa uns animes de fantasia",
            "o que eu assisto agora",
            "alguma sugestao de anime",
            "recomendacoes de romance por favor",
            "manda ai uns isekai bons",
            "quero algo leve pra ver",
            "me mostra animes de esporte da biblioteca",
            "indica um filme de anime",
            "to querendo ver algo de misterio",
            "arruma um anime parecido com esse",
            "quais animes voce recomenda",
            "me da opcoes de comedia romantica",
            "solta ai tres acoes de fora",
            "preciso de um anime pra maratonar",
            "quero um shounen bom pra comecar",
            "me recomenda algo da minha biblioteca",
            "tem algum romance bom ai",
            "o que tem de bom pra assistir",
            "joga ai uns animes de suspense",
            "bota uma lista de aventura pra mim",
            "quero ver um anime de luta",
            "me indica algo fofinho e calminho",
            "recomenda uns animes curtos",
            "quero um anime que faca chorar",
            "manda opcoes de ficcao cientifica",
            "separa cinco comedias de fora da biblioteca",
            "to sem ideia do que assistir",
            "me ajuda a escolher um anime",
            "qual anime eu vejo hoje a noite",
            "sugestoes de anime de terror por favor",
            "quero algo na vibe de romance escolar",
            "me recomenda um anime tipo esse que eu vi",
            "indica ai um drama bem triste",
            "quero comecar um anime novo esse fim de semana",
            "manda uns animes bem avaliados",
            "o que voce separaria pra mim assistir",
            "quero ver algo diferente hoje",
            "me passa uns romances que eu nao tenho",
            "recomenda anime de mecha",
            "to afim de uma comedia pra rir muito",
            "quero um anime de detetive",
            "separa ai algo de sobrenatural",
            "me indica um slice of life calminho",
            "quais sao os animes em alta pra assistir",
            "quero um anime com muita porrada",
        ),
        ReiIntent.COMUNIDADE to listOf(
            "qual a nota de frieren",
            "o que falam no forum de naruto",
            "me mostra as reviews de one piece",
            "como estao as discussoes de jujutsu",
            "o que a galera achou desse anime",
            "tem review desse anime no anilist",
            "qual a avaliacao da comunidade",
            "me traz os topicos do forum",
            "o pessoal ta gostando da temporada nova",
            "quero ver os comentarios do episodio seis",
            "feed de atividades desse anime",
            "o que comentaram sobre o episodio de hoje",
            "nota do anilist desse anime",
            "reviews em portugues desse anime",
            "a comunidade aprovou esse anime",
            "me mostra o que falam dele por ai",
            "discussoes recentes sobre esse anime",
            "quantas reviews tem esse anime",
            "o forum ta falando o que dele",
            "me passa as avaliacoes dos usuarios",
            "o que o povo achou do final",
            "tem topico sobre o episodio final",
            "quero ler opinioes da comunidade",
            "como ta a recepcao desse anime",
            "me traz duas reviews sem spoiler",
            "atividades recentes da comunidade",
            "o que escreveram nas reviews",
            "nota media que deram pra ele",
            "comentarios sobre a nova temporada",
            "me mostra discussoes do episodio um",
            "a galera reclamou de que nesse anime",
            "reviews boas e ruins desse anime",
            "o que falam dele no anilist",
            "topicos populares desse anime",
            "me passa o feed dele",
            "como a comunidade avaliou o episodio",
            "quero ver a nota e as reviews",
            "discussao sobre o manga dele",
            "o pessoal curtiu o episodio novo",
            "me traz comentarios recentes dele",
            "avaliacao geral da galera",
            "o que andam falando desse anime",
            "reviews traduzidas dele",
            "forum do episodio tres",
            "me mostra tres topicos recentes",
            "a nota dele subiu ou caiu",
            "o que os fas estao dizendo",
            "quero acompanhar as discussoes dele",
            "me passa as reviews mais recentes",
            "como ta o clima na comunidade dele",
            "comentarios dos fas sobre ele",
            "mais reviews dele",
            "mais topicos dele",
            "mais comentarios dele",
            "mais discussoes dele",
            "a galera curtiu esse anime",
            "o povo fala bem dele",
            "o fandom gostou da temporada",
            "muita gente assistiu esse anime",
            "esse anime e popular entre os fas",
            "a galera dropou esse anime",
            "o pessoal avaliou bem esse final",
            "tem gente comentando esse episodio",
            "os fas aprovaram esse anime",
            "a comunidade gostou ou odiou",
        ),
        ReiIntent.CONTEXTO_CONTINUACAO to listOf(
            "mais",
            "manda mais",
            "continua",
            "segue dai",
            "e o segundo",
            "o segundo da lista",
            "tenta de novo",
            "volta pra lista anterior",
            "mais tres",
            "continua a lista",
            "e depois desse",
            "o terceiro ai",
            "mostra o proximo",
            "segue com os outros",
            "volta pra minha lista",
            "e o primeiro",
            "quero o resto",
            "manda os outros",
            "continua de onde parou",
            "e esse ai",
            "o quarto daquela lista",
            "mais opcoes",
            "tenta outra vez",
            "retoma dai",
            "e o de romance",
            "volta um pouco",
            "o ultimo que voce mostrou",
            "segue a lista de comedia",
            "mais uns ai",
            "e o segundo de romance",
            "continua mostrando",
            "proximos por favor",
            "e dai",
            "depois disso o que vem",
            "mostra mais dele",
            "o outro que voce falou",
            "volta pra lista de acao",
            "e o quinto",
            "segue dai mesmo",
            "manda o resto da lista",
            "continua por favor",
            "e o proximo episodio",
            "tenta de novo ai",
            "o segundo da lista antiga",
            "mais desse genero",
            "e os outros tres",
            "retomando dai",
            "volta pra onde a gente estava",
            "segue com isso",
            "o primeiro da outra lista",
            "continua a recomendacao",
            "manda mais uns",
            "e aquele outro que voce citou",
            "volta naquela parte de antes",
            "o de cabelo azul da lista",
            "esse ai que voce mostrou",
            "e o outro personagem que apareceu",
            "fala mais daquele que voce citou",
            "o segundo ai quantas temporadas",
            "volta pra aquele anime de antes",
        ),
        ReiIntent.CAPACIDADE to listOf(
            "voce consegue recomendar anime",
            "o que voce sabe fazer",
            "voce pode buscar no anilist",
            "consegue ver minha biblioteca",
            "voce funciona sem internet",
            "da pra voce ler reviews",
            "voce consegue traduzir isso",
            "o que voce consegue fazer por mim",
            "voce pode me ajudar com o que",
            "consegue lembrar do que eu falei",
            "voce sabe pesquisar anime",
            "da pra pedir recomendacao pra voce",
            "voce consegue abrir o episodio",
            "voce pode baixar anime pra mim",
            "o que voce nao consegue fazer",
            "voce entende portugues",
            "consegue responder em ingles",
            "voce pode ver meus favoritos",
            "da pra voce organizar minha biblioteca",
            "voce consegue comparar dois animes",
            "o que mais voce faz",
            "voce sabe contar episodios",
            "consegue me mostrar a nota",
            "voce pode falar comigo por voz",
            "voce aprende comigo",
            "da pra usar voce offline",
            "voce consegue resumir um topico",
            "voce pode criar uma lista",
            "o que voce pode fazer aqui",
            "voce sabe o que eu assisti",
            "consegue procurar fora da biblioteca",
            "voce pode apagar minha memoria",
            "da pra voce favoritar um anime",
            "voce entende quando eu escrevo errado",
            "consegue entender giria",
            "voce pode me avisar de episodio novo",
            "o que voce sabe sobre anime",
            "voce funciona no celular",
            "consegue fazer conta",
            "voce pode traduzir review",
            "da pra conversar com voce",
            "voce sabe recomendar por genero",
            "voce consegue ver o forum",
            "o que da pra fazer com voce",
            "voce pode mudar sua personalidade",
            "consegue lembrar meu nome",
            "voce sabe mexer no aplicativo",
            "da pra voce assistir comigo",
            "voce pode me ensinar japones",
            "consegue escrever uma historia",
        ),
        ReiIntent.FACTUAL to listOf(
            "quantos episodios tem frieren",
            "quantas temporadas tem naruto",
            "quando lancou esse anime",
            "quem e o autor desse manga",
            "qual o estudio que fez esse anime",
            "sinopse desse anime",
            "do que se trata esse anime",
            "quem dubla o protagonista",
            "em que ano saiu one piece",
            "qual a duracao de cada episodio",
            "esse anime ja terminou",
            "tem quantos capitulos o manga",
            "quem criou dragon ball",
            "qual o genero desse anime",
            "quantos minutos tem o filme",
            "quando estreia a proxima temporada",
            "esse anime e adaptacao de que",
            "qual a idade do personagem principal",
            "onde se passa a historia",
            "que dia e hoje",
            "que horas sao",
            "quanto e dois mais dois",
            "qual a capital do japao",
            "quem escreveu esse livro",
            "quantos anos tem o autor",
            "esse anime tem continuacao",
            "qual o nome do personagem principal",
            "quantas temporadas faltam pra acabar",
            "o manga ja acabou",
            "qual a ordem pra assistir essa serie",
            "esse filme e canonico",
            "quantos episodios tem a segunda temporada",
            "quando sai o episodio novo",
            "qual a classificacao indicativa dele",
            "quem canta a abertura",
            "de que ano e esse anime",
            "quantos volumes tem o manga",
            "esse anime e dublado",
            "tem dublagem em portugues",
            "qual o titulo original dele",
            "me conta a historia desse anime",
            "resumo da sinopse dele",
        ),
        ReiIntent.OPINIAO to listOf(
            "vale a pena assistir frieren",
            "esse anime e bom",
            "o que voce acha desse anime",
            "voce gostou dele",
            "qual o melhor anime de romance",
            "esse anime presta",
            "na sua opiniao qual e melhor",
            "voce acha que vale meu tempo",
            "esse final foi bom ou ruim",
            "qual anime voce prefere",
            "me diz se e bom mesmo",
            "voce recomenda ou nao esse",
            "acha que eu vou gostar",
            "esse anime e superestimado",
            "qual e o melhor shounen na sua opiniao",
            "voce curtiu a temporada nova",
            "esse anime merece a fama que tem",
            "o que voce achou do final",
            "vale a pena continuar assistindo",
            "esse e melhor que o outro",
            "na sua visao esse anime e fraco",
            "voce acha ele chato",
            "me fala sua opiniao dele",
            "qual dos dois e mais legal",
            "esse anime e tudo isso mesmo",
            "voce acha que eu devo assistir",
            "opiniao sincera sobre esse anime",
            "ele e bom de verdade ou e hype",
            "qual seu anime favorito",
            "voce prefere romance ou comedia",
            "acha esse personagem legal",
            "esse anime envelheceu bem",
            "vale a pena ver o filme dele",
            "o que voce pensa desse anime",
            "ele e melhor que naruto",
            "voce acha a historia bem feita",
            "me convence a assistir ele",
            "esse anime e ruim mesmo",
            "qual nota voce daria pra ele",
            "voce acha que ele merece mais nota",
            "opiniao sobre a nova temporada",
            "esse protagonista e carismatico",
            "acha o ritmo dele lento",
            "vale a pena maratonar ele",
            "qual o anime mais bonito que voce conhece",
            "voce gostou do episodio de hoje",
            "me diz o que voce achou dele",
            "esse anime e pra mim",
            "acha que combina com meu gosto",
            "qual o pior anime que voce ja viu",
            "comedia e boa pra comecar",
            "drama e um genero bom pra iniciar",
            "qual voce escolheria pra mim",
            "escolhe um pra mim ai rei",
            "esse genero vale a pena comecar",
            // seq11: familia temporal/compensa.
            "vale a pena assistir esse anime hoje em dia",
            "esse anime ainda vale a pena hoje",
            "compensa assistir esse anime ainda",
            "compensa ver esse anime hoje em dia",
        ),
        ReiIntent.SOCIAL to listOf(
            "oi",
            "ola rei",
            "tudo bem com voce",
            "bom dia",
            "boa noite",
            "obrigado rei",
            "valeu pela ajuda",
            "tchau ate mais",
            "como voce esta",
            "e ai rei beleza",
            "kkkk muito bom",
            "voce e muito legal",
            "adorei conversar com voce",
            "boa tarde rei",
            "fala ai",
            "opa tudo certo",
            "obrigado pela recomendacao",
            "voce e meu amigo",
            "que bom falar com voce",
            "saudades de voce",
            "como foi seu dia",
            "estou feliz hoje",
            "estou triste hoje",
            "estou cansado",
            "meu dia foi otimo",
            "to entediado",
            "so passei pra dar oi",
            "voce ta bem",
            "fala comigo rei",
            "boa noite dorme bem",
            "ate amanha rei",
            "muito obrigado mesmo",
            "valeu rei voce e demais",
            "oi sumido",
            "e ai como ta",
            "tudo tranquilo por ai",
            "que legal voce",
            "gostei de voce",
            "voce e engracado",
            "kkkk voce e demais",
            "obrigado por tudo",
            "so queria conversar um pouco",
            "me faz companhia",
            "to sozinho aqui",
            "bom dia rei como voce acordou",
            "fala rei tudo bem",
            "ei rei",
            "que saudade",
            "voltei rei",
            "cheguei",
            "boa noite rei ate amanha",
            "tmj rei valeu",
            "fala ai qual foi a boa",
            "conversa comigo um pouco rei",
            "bro esse episodio foi insano",
        ),
        ReiIntent.AJUDA_APP to listOf(
            "como importo meus animes",
            "onde fica minha biblioteca",
            "como favoritar um anime",
            "como baixo um episodio",
            "o player nao abre o video",
            "como mudo o tema do app",
            "onde ficam as configuracoes",
            "como adiciono uma pasta",
            "o app nao reconheceu meu arquivo",
            "como apago um anime da biblioteca",
            "como marco como assistido",
            "onde vejo meu historico",
            "como faco backup dos meus dados",
            "o video ta travando no app",
            "como ativo a legenda",
            "como mudo a velocidade do player",
            "onde fica a lista de favoritos",
            "como organizo minha colecao",
            "como renomeio um anime",
            "o app fechou sozinho",
            "como atualizo o aplicativo",
            "onde vejo as conquistas",
            "como troco minha foto de perfil",
            "como personalizo meu perfil",
            "o download nao funciona",
            "como limpo o cache",
            "onde fica o historico de conversas",
            "como apago uma conversa",
            "como mudo a personalidade do rei",
            "o que significa esse icone",
            "como pesquiso um anime no app",
            "onde encontro os episodios baixados",
            "como continuo de onde parei",
            "o app ta lento",
            "como sincronizo com o anilist",
            "onde mudo o idioma",
            "como desativo as notificacoes",
            "como volto pra tela inicial",
            "o video nao tem som",
            "como coloco em tela cheia",
            "onde fica a lixeira",
            "como recupero um anime apagado",
            "como exporto minha lista",
            "o app nao abre mais",
            "como reinstalo sem perder dados",
            "onde vejo o espaco ocupado",
            "como ordeno a biblioteca por nome",
            "como filtro por genero no app",
            "o que faz esse botao",
            "como uso o aplicativo",
            "onde vejo o que ja assisti",
            "onde fica o que eu ja assisti",
            "onde vejo os animes assistidos",
        ),
        ReiIntent.MEMORIA to listOf(
            "lembra que eu gosto de romance",
            "guarda isso pra mim",
            "o que voce sabe de mim",
            "voce lembra meu nome",
            "apaga sua memoria de mim",
            "lembra do que eu te falei ontem",
            "guarda que meu anime favorito e esse",
            "nao esquece disso",
            "o que voce guardou sobre mim",
            "voce lembra do que eu gosto",
            "apaga o que voce sabe de mim",
            "lembra que eu nao gosto de terror",
            "guarda minha preferencia",
            "voce tem memoria",
            "como funciona sua memoria",
            "o que voce lembra da nossa conversa",
            "esquece o que eu falei",
            "lembra que eu prefiro dublado",
            "guarda esse fato sobre mim",
            "voce lembra quantos anos eu tenho",
            "meu nome e reinan lembra",
            "nao guarda isso nao",
            "pode guardar essa informacao",
            "o que voce anotou de mim",
            "apaga essa lembranca",
            "voce lembra onde eu moro",
            "lembra que eu estudo de manha",
            "guarda que eu odeio spoiler",
            "sua memoria ta ativada",
            "como apago sua memoria",
            "voce esquece as coisas",
            "lembra do meu gosto pra anime",
            "guarda meu aniversario",
            "o que voce sabe sobre meu gosto",
            "voce lembra da ultima conversa",
            "nao quero que voce guarde isso",
            "pode lembrar disso pra depois",
            "voce guardou o que eu falei",
            "me mostra suas memorias de mim",
            "apaga tudo que voce sabe",
            "lembra que eu so assisto dublado",
            "guarda que eu gosto de comedia romantica",
            "voce lembra meu genero favorito",
            "o que voce aprendeu sobre mim",
            "esquece meu nome",
            "lembra de mim",
            "sua memoria e permanente",
            "onde fica guardado o que voce sabe de mim",
            "voce lembra o que eu pedi ontem",
            "guarda isso na memoria",
            "qual foi o ultimo que eu vi",
            "o que eu terminei por ultimo",
            "eu ja assisti esse anime",
            "ja vi esse ai ou nao",
            "quantos episodios eu ja assisti",
            "em que episodio eu parei",
            "o que eu estava vendo antes",
            "qual genero eu mais vejo",
            "do que eu mais gosto de assistir",
            "o que eu tenho salvo aqui",
            "esse anime esta na minha biblioteca",
            "quantos animes eu tenho salvo",
            "quais eu comecei e nao terminei",
            "eu ja favoritei esse anime",
            "lembra se eu ja vi esse",
            "meu historico de anime assistido",
            "o que eu vi ontem a noite",
            "qual foi o anime que eu acabei",
            "eu terminei esse anime ja",
            "meus favoritos sao quais",
            // R20: progresso pessoal e memoria, nao factual
            // da obra (padrao geral, sem frase de bateria).
            "quantos capitulos eu ja li desse",
            "em que parte eu parei de assistir",
            "o que eu ja vi ate agora",
            "quais animes eu ja acabei",
            "eu ja comecei esse anime ou nao",
            "meu progresso nesse anime ta como",
            "o ultimo episodio que eu vi foi qual",
            "quantos eu ja assisti da minha lista",
            "eu favoritei quais animes mesmo",
            "o que ficou faltando pra eu terminar",
        ),
        ReiIntent.OUTRO to listOf(
            "qual a capital da franca",
            "me conta uma piada",
            "receita de bolo de chocolate",
            "quem ganhou a copa do mundo",
            "previsao do tempo pra amanha",
            "quanto ta o dolar hoje",
            "meu cachorro comeu chocolate",
            "como se diz obrigado em japones",
            "traduza essa frase pro ingles",
            "quem e o presidente do brasil",
            "quantos habitantes tem sao paulo",
            "receita de brigadeiro",
            "meu bolo de romance deu errado",
            "o jogo de futebol ontem foi bom",
            "cotacao do bitcoin",
            "como faco um curriculo",
            "me ajuda com a liçao de matematica",
            "quem inventou o aviao",
            "qual o maior pais do mundo",
            "me escreve um poema",
            "faz uma redacao pra mim",
            "como consertar meu celular quebrado",
            "meu carro nao liga",
            "preco da gasolina",
            "quem ganhou o jogo ontem",
            "horoscopo de hoje",
            "me da os numeros da loteria",
            "como plantar tomate",
            "meu gato ta doente",
            "receita de pizza caseira",
            "qual a distancia ate a lua",
            "quem pintou a mona lisa",
            "me conta uma historia de terror inventada",
            "como ganhar dinheiro rapido",
            "meu computador nao liga",
            "qual a senha do wifi",
            "me ajuda a estudar pra prova",
            "quem descobriu o brasil",
            "como fazer cafe",
            "meu time perdeu de novo",
            "qual o resultado da eleicao",
            "me escreve uma carta de amor",
            "como trocar o pneu do carro",
            "previsao de chuva pro fim de semana",
            "quem e o homem mais rico do mundo",
            "me da uma dica de treino na academia",
            "como emagrecer rapido",
            "meu chefe ta bravo comigo",
            "qual a melhor receita de feijoada",
            "asdfghjkl",
            "blablabla qualquer coisa",
            "vai chover amanha na minha cidade",
            "baixa esse arquivo pra mim agora",
            "apaga esse arquivo do celular",
            "resolve essa conta de matematica",
            "previsao do tempo pra hoje",
        ),
    )
    }


    /** pBA rodada7: expansao das baterias
     * treino-*.md/treino50-*.md (154 frases,
     * titulos trocados por "esse anime" pra
     * nao decorar titulo; held-out da rodada3
     * ficou fora do treino e subiu de 52 pra
     * 62/69 no espelho de calibracao). */
    private val BATTERY_EXAMPLES:
        Map<ReiIntent, List<String>> by lazy { mapOf(
        ReiIntent.RECOMENDACAO to listOf(
            "me da 3 de ficcao de fora",
            "quero 8 comedias que eu nao tenho",
            "uns 5 de fantasia do anilist ai",
            "agora portugues 1 drama de fora",
            "indica 1 filme pra ver com meu pai",
            "me indica 1 anime de romance de fora",
            "me indica um anime curto pra maratonar hj",
            "me mostra 4 romances da biblioteca",
            "me mostra seis da minha biblioteca pra escolher",
            "me recomenda 2 parecidos de fora",
            "na minha biblioteca tem algum de terror bom",
            "passa 4 de aventura de fora",
            "quero 2 de misterio de fora",
            "quero de fora da biblioteca nao os meus",
            "recomenda 3 romances de fora da minha biblioteca",
            "ta serio agora 2 de misterio de fora",
            "top 7 de ficcao cientifica fora da biblioteca",
            "uns 5 de esporte de fora ai pfv",
            "vc recomenda esse anime fala ai sem enrolar",
            "2 da biblioteca de drama",
            "2 de acao de fora",
            "3 de acao e 2 de comedia de fora",
            "3 de comedia de fora",
            "3 de drama de fora",
            "3 de fantasia de fora",
            "3 de romance e 3 de acao de fora",
            "3 de terror de fora",
            "5 de acao do anilist",
            "8 de fantasia de fora",
            "busca no anilist nao na biblioteca 3 de esporte",
            "so um o melhor de romance fora da biblioteca",
            "to meio pra baixo hoje indica algo que anime",
            "tres de acao do anilist",
            "2 de romance e 3 de acao tudo de fora",
            "3 romances de fora",
            "4 comedias de fora",
            "5 comedias de fora",
            "5 romances de fora",
            "da pra assistir offline",
            "dame 3 de aventura",
            "entao prova o que eu tenho de acao na biblioteca",
            "me indika 3 de comedia romntica q eu n tenho",
        ),
        ReiIntent.COMUNIDADE to listOf(
            "cual es la nota de esse anime",
            "da pra pesquisar review de anime contigo",
            "nem nota nem forum so reviews feed",
            "nota score e rating de esse anime",
            "qual a nota do esse anime 2",
            "qual nota de esse anime mesmo esqueci",
            "tenta de novo mas so a nota",
            "voltando e o forum de esse anime",
            "como vejo a nota da comunidade",
            "discussao do episodio vinte e tres",
            "e nao precisa reviews so nota e temporadas",
            "em portugues agora e a nota",
            "feed geral topicos movimentados sem reviews",
            "nao posta nada so ler reviews",
            "nota e reviews de esse anime",
            "o povo gostou mais de qual",
            "o que falam de esse anime no forum",
            "qual a nota de esse anime no anilist",
            "qual dos dois tem nota maior",
            "so a nota de esse anime mais nada",
            "spy x familly s2 nota rapidin",
            "tu le o forum do anilist",
            "vai tenta de novo mas so a nota",
            "apos falar de um anime e a nota dele",
            "da pra vc ver minha nota de um anime",
            "esse anime nota reviews forum",
            "forum de esse anime s2",
            "me resume as reviews de esse anime sem ingles",
            "nota de esse anime s3",
            "nota de kaguya sama love is war ultra romantic",
            "nota de one punch man",
            "o terceiro tem quantas temporadas e qual a nota",
            "qual a nota e as reviews de esse anime",
            "reviews de esse anime arco do distrito do entretenimento",
            "reviews de esse anime s2",
            "discussao do episodio sete",
            "e a nota de esse anime final season part 3",
            "esse anime nota e o que falam no forum dele",
            "me fala a nota as reviews e quantas temporadas tem",
            "me fala nota reviews",
            "me fala nota reviews e quantas temporadas tem esse anime",
            "nota da 2 temporada reviews da 1 de esse anime",
        ),
        ReiIntent.CONTEXTO_CONTINUACAO to listOf(
            "agora tenta de novo aquele de jujutsu",
            "apos erro de busca tenta de novo",
            "apos cards o segundo parece bom",
            "mais 3 parecidos com ele sem repetir nenhum",
            "nao era isso eu falei fora da biblioteca",
            "nao era o segundo nao era o quarto",
            "o segundo da lista de terror",
            "o terceiro tem titulo em portugues",
            "volta pro portugues e me da mais 2",
            "compara ele com o primeiro",
            "eu falei fora da biblioteca",
            "mais mas de comedia agora",
            "muda pra fora da biblioteca",
            "o ultimo e muito triste",
            "tenta de novo ai rei",
            "volta pra lista o terceiro",
            "o primeiro de todos",
            "tenta ai de novo",
            "adorei o segundo",
            "tentar de novo",
            "vai de novo",
            "de novo",
            "mais 2",
            "mais 3",
            "mais 8",
            "mais dois",
            "o primeiro",
            "o segundo",
            "recomenda 4 de fora nada de romance e depois mais 4 sem repetir",
        ),
        ReiIntent.CAPACIDADE to listOf(
            "consegue me indicar uns 3 de romance",
            "voce consegue favoritar esse anime pra mim",
            "consegue abrir o ep pra mim",
            "tu sabe procurar anime fora da minha biblioteca",
            "vc consegue me recomendar anime",
            "voce consegue me mostrar o episodio 3 de esse anime agora",
            "sem wi fi voce ainda consegue ver a nota de esse anime",
        ),
        ReiIntent.FACTUAL to listOf(
            "tu sabe quantos animes eu tenho salvo",
            "e quantas temporadas tem esse anime",
            "esse anime tem quantos episodios mesmo",
            "esse anime tem quantas temporadas",
            "queria so quantas temporadas tem",
            "a 2 temporada de esse anime ja acabou de lancar",
        ),
        ReiIntent.OPINIAO to listOf(
            "bleach presta ou e so nostalgia minha",
            "anime de romance e bom msm",
            "na sua opiniao romance ou acao escolhe um",
            "o q vc acha de isekai",
            "qual o melhor anime de todos",
            "sim ou nao sem explicar steins gate e bom",
            "o segndo ai presta",
        ),
        ReiIntent.SOCIAL to listOf(
            "vc tem namorada kkk",
            "boa noite rei",
            "fala ai rei",
            "kkkkk boa rei",
            "to triste hj",
            "chega valeu",
            "valeu fui",
            "kkkkk",
            "obrigado",
            "tchau",
        ),
        ReiIntent.AJUDA_APP to listOf(
            "o app ta travando faz oq",
            "onde vejo os animes q favoritei",
            "como adiciono anime na biblioteca",
            "como apago nossa conversa",
            "onde fica meu historico",
        ),
        ReiIntent.MEMORIA to listOf(
            "esquece que eu gosto de terror nunca guardado",
            "lembra que meu nome e rei",
            "vc lembra do que eu te falei antes",
            "vc guarda oq eu falo",
            "nao guarda",
            "sim guarda",
        ),
    )
    }

    /** Rodada24: consulta pessoal (memoria) x fato da obra,
     * exemplos novos, sem frase de bateria held-out. */
    private val RODADA24_EXAMPLES:
        Map<ReiIntent, List<String>> by lazy { mapOf(
        ReiIntent.RECOMENDACAO to listOf(
            "separa um suspense curto pro meu domingo",
            "quero uma comedia romantica fora do radar",
            "sugere um filme de aventura pra familia toda",
            "me arruma algo na linha de pirata espacial",
            "quero um drama adulto sem enrolacao",
            "manda dois titulos de esporte escolar",
        ),
        ReiIntent.COMUNIDADE to listOf(
            "o forum anda agitado com esse episodio",
            "a recepcao do publico foi fria ou calorosa",
            "quantas avaliacoes esse titulo juntou no site",
            "a nota media dos fas subiu esse mes",
            "tem discussao ativa sobre esse vilao",
            "o pessoal do servidor vive citando essa cena",
        ),
        ReiIntent.FACTUAL to listOf(
            "quantos volumes esse manga alcancou ate hoje",
            "quem compoe a trilha sonora desse filme",
            "a obra original e romance ou quadrinhos",
            "quantos minutos dura o episodio especial",
            "qual produtora bancou essa temporada nova",
            "quantas paginas tem o primeiro volume",
            "essa serie adapta qual arco da obra",
            "tem cena escondida depois dos creditos",
        ),
        ReiIntent.OPINIAO to listOf(
            "tu curtiu o desfecho ou achou corrido demais",
            "esse roteiro te convence de verdade",
            "qual temporada tu defende ate o fim",
            "o protagonista carrega a serie nas costas",
            "vale maratonar no feriado ou melhor passar",
            "essa animacao envelheceu mal na tua visao",
        ),
        ReiIntent.MEMORIA to listOf(
            "eu ja fechei esse titulo ou ainda falta",
            "quantos titulos eu ja fechei na colecao",
            "meu progresso nesse titulo parou onde",
            "eu li ate qual capitulo desse manga",
            "tenho esse titulo guardado na colecao",
            "qual titulo eu abandonei no meio do caminho",
            "o que ficou pendente na minha colecao",
            "meu gosto pende pra qual genero",
            "eu costumo largar serie muito longa",
            "quantos filmes eu marquei como vistos",
            "esse titulo ja passou pela minha colecao",
            "qual genero eu vivo procurando aqui",
            "eu ja favoritei algum titulo de esporte",
            "sera que eu cheguei a comecar esse",
            "o ultimo titulo que eu fechei foi qual",
            "quantos capitulos faltam pra eu fechar esse manga",
            "eu parei em qual episodio dessa serie",
            "minha colecao tem quantos titulos de terror",
            "o que eu assisti no mes passado",
            "eu ja vi a temporada anterior dessa serie",
            "meu historico ta cheio de que genero",
            "qual titulo eu salvei por ultimo",
            "eu prefiro legenda ou dublagem mesmo",
            "do que eu mais fujo quando escolho anime",
        ),
    )
    }

    // Rodada25: capacidade forma x tema + contraste sem modal.
    private val RODADA25_EXAMPLES:
        Map<ReiIntent, List<String>> by lazy { mapOf(
        ReiIntent.CAPACIDADE to listOf(
            "voce consegue guardar meu genero favorito pra depois",
            "vc pode lembrar que eu prefiro legenda sempre",
            "tu sabe anotar o que eu curto assistir",
            "da pra voce guardar minha preferencia de dublagem",
            "tem como voce lembrar do estilo que eu mais vejo",
            "voce e capaz de guardar o que eu te conto",
            "voce da conta de lembrar minhas preferencias",
            "consegue lembrar dos titulos que eu ja fechei",
            "voce pode anotar que eu fujo de terror pesado",
            "sera que voce consegue guardar meu gosto pra proxima conversa",
            "voce sabe guardar informacao sobre meu gosto",
            "da pra vc lembrar em que ponto eu parei na serie",
            "voce consegue indicar algo no meu estilo",
            "vc sabe sugerir titulo parecido com o que eu curto",
            "da pra voce montar uma selecao de romance pra mim",
            "tem como voce escolher um drama pra eu ver hoje",
            "voce pode separar uns titulos de comedia ai",
            "tu consegue recomendar fora da minha colecao",
            "voce e capaz de indicar pelo meu humor do dia",
            "consegue sugerir algo curto pra maratonar",
            "voce consegue abrir a tela de favoritos pra mim",
            "vc sabe baixar capitulo pra ver sem internet",
            "da pra voce organizar os titulos por genero",
            "tem como voce importar minha pasta de videos",
            "voce pode apagar um titulo da colecao por mim",
            "tu consegue marcar um episodio como visto",
            "voce sabe mexer nas configuracoes do player",
            "consegue trocar a legenda do episodio pra mim",
            "pra que voce serve aqui dentro",
            "o que voce faz nesse aplicativo",
            "como e que voce funciona por dentro",
            "voce entende giria e escrita errada",
            "voce manja de manga alem de anime",
            "voce aprende com as nossas conversas",
            "sem wifi voce continua respondendo",
            "que tipo de pedido voce aceita aqui",
        ),
        ReiIntent.MEMORIA to listOf(
            "guarda meu genero favorito pra depois",
            "lembra que eu prefiro legenda sempre",
            "voce lembra do estilo que eu mais vejo",
            "anota que eu fujo de terror pesado",
            "voce guarda o que eu te conto",
            "em que ponto eu parei na serie",
            "voce sabe meu genero favorito",
            "sabe em que ponto eu parei",
            "voce sabe o que eu curto assistir",
            "sabe o que eu gosto de ver",
            "voce sabe quais generos eu prefiro",
            "sabe meu estilo de anime",
            "voce lembra do que eu curto",
            "voce guarda minhas preferencias",
            "sabe onde eu parei na serie",
            "voce sabe meu horario de estudo",
        ),
        ReiIntent.RECOMENDACAO to listOf(
            "indica algo no meu estilo ai",
            "sugere um titulo parecido com o que eu curto",
            "monta uma lista de romance pra mim",
            "escolhe um drama pra eu ver hoje",
            "separa uns titulos de comedia ai",
            "recomenda algo fora da minha colecao",
            "quero algo curto pra maratonar",
            "voce indica um romance bom ai",
        ),
        ReiIntent.AJUDA_APP to listOf(
            "como abro a tela de favoritos",
            "onde baixo capitulo pra ver sem internet",
            "como organizo os titulos por genero",
            "como importo minha pasta de videos",
            "como apago um titulo da colecao",
            "onde marco um episodio como visto",
            "como mexo nas configuracoes do player",
            "onde troco a legenda do episodio",
        ),
    )
    }

    private val SLANG by lazy { mapOf(
        "vc" to "voce", "vcs" to "voces", "pra" to "para",
        "pro" to "para", "ta" to "esta", "to" to "estou",
        "tou" to "estou", "pq" to "porque", "tbm" to "tambem",
        "tb" to "tambem", "hj" to "hoje", "agr" to "agora",
        "dps" to "depois", "mt" to "muito", "mto" to "muito",
        "blz" to "beleza", "vlw" to "valeu", "obg" to "obrigado",
        "pfv" to "por favor", "kd" to "cade", "q" to "que",
        "n" to "nao", "nn" to "nao", "eh" to "e",
        "eps" to "episodios", "ep" to "episodio",
        "favs" to "favoritos", "fav" to "favoritos",
        "cel" to "celular",
    )
    }

    internal class Model(
        val idf: Map<String, Double>,
        /** log P(feature|intenção) pré-computado por intenção. */
        val logProb: Map<ReiIntent, Map<String, Double>>,
        /** log P(feature ausente na intenção|intenção), suavização. */
        val defaultLogProb: Map<ReiIntent, Double>,
        val logPrior: Map<ReiIntent, Double>,
        val exampleCount: Int,
    )

    /** Asset do corpus de treino (seções `# peso=<double>`). */
    const val CORPUS_ASSET = "reiia/clf-corpus.txt"

    /** Corpus v2 51 MB em 6 partes (a API do GitHub
     * recusa blob unico desse tamanho), so no source set
     * reiTest (fora da loja); so entra com
     * [ReiClfV2Toggle] ligado, lido em sequencia. */
    val CORPUS_V2_ASSETS: List<String> =
        (1..6).map { "reiia/clf-corpus-v2-parte-0$it.txt" }

    /** Suplemento destilacao (2.325 frases dificeis
     * peso 2.0, familias seq1-52), so reiTest. */
    const val DESTILACAO_ASSET = "reiia/clf-destilacao.txt"

    /** Margem de preferencia certo x errado (pares
     * estilo DPO/APO offline): multiplica o peso do
     * suplemento no treino do aluno. */
    internal const val DESTILACAO_MARGEM = 1.5

    /** Log interno da troca de modelo (B4 juiz25). */
    private const val TAG = "ReiClf"

    /** Peso dos exemplos embutidos quando o corpus entra: o
     * embutido é curado à mão, o corpus é sintético em volume. */
    internal const val EMBEDDED_WEIGHT = 5.0

    private val WEIGHT_HEADER =
        Regex("""#\s*peso=([0-9]+(?:\.[0-9]+)?)""")
    private val INTENT_BY_ID =
        ReiIntent.entries.associateBy { it.id }

    /** Doc de treino com peso (1.0 = doc comum; 0.1 = corpus). */
    internal data class WeightedExample(
        val intent: ReiIntent,
        val text: String,
        val weight: Double,
    )

    // Modelo embutido: treino preguiçoso e sincronizado, primeira
    // classificação paga 774 frases curtas (milissegundos).
    private val embeddedModel: Model by lazy {
        trainWeighted { embeddedDocs(1.0) }
    }

    // Modelo com corpus, quando o treino em background termina.
    // @Volatile: a troca é uma escrita só, classify nunca vê meio
    // modelo; até a troca (ou se ela nunca vier) vale o embutido.
    @Volatile
    private var corpusModel: Model? = null

    private val initStarted = AtomicBoolean(false)

    // Modelo v2 (51 MB), treinado ao ligar o toggle reiTest.
    @Volatile
    private var v2Model: Model? = null

    private val initV2Started = AtomicBoolean(false)

    // Modelo destilacao (base ativa + suplemento).
    @Volatile
    private var destilacaoModel: Model? = null

    private val initDestilacaoStarted = AtomicBoolean(false)

    private fun currentModel(): Model {
        val dest = destilacaoModel
        if (dest != null && ReiDestilacaoToggle.ativo()) {
            return dest
        }
        val v2 = v2Model
        if (v2 != null && ReiClfV2Toggle.ativo()) return v2
        return corpusModel ?: embeddedModel
    }

    /** Corpus já treinado e ativo? (diagnóstico/teste) */
    val corpusLoaded: Boolean get() = corpusModel != null

    /** Corpus v2 treinado (toggle pode estar desligado). */
    val v2Loaded: Boolean get() = v2Model != null

    /** Destilacao treinada (toggle pode estar desligado). */
    val destilacaoLoaded: Boolean
        get() = destilacaoModel != null

    /** Nº de exemplos do modelo ativo (embutido ou com corpus). */
    val exampleCount: Int get() = currentModel().exampleCount

    /** Nº de exemplos embutidos no código (orçamento de fonte). */
    val embeddedExampleCount: Int
        get() = EXAMPLES.values.sumOf { it.size } +
            BATTERY_EXAMPLES.values.sumOf { it.size } +
            RODADA24_EXAMPLES.values.sumOf { it.size } +
            RODADA25_EXAMPLES.values.sumOf { it.size }

    /** Nº de features unigrama+bigrama do modelo ativo. */
    val vocabularySize: Int get() = currentModel().idf.size

    /** Tempo do treino do corpus (ms), null = ainda embutido. */
    @Volatile
    var corpusTrainMs: Long? = null
        private set

    @Volatile
    var v2TrainMs: Long? = null
        private set

    @Volatile
    var destilacaoTrainMs: Long? = null
        private set

    /**
     * B4 juiz25: sinal interno de qual modelo responde —
     * "embutido docs=N" antes da troca, "corpus-pronto
     * docs=N vocab=V treinoMs=T" depois. Sem ele a troca no
     * meio da conversa (e a falha silenciosa do asset) era
     * invisível pra equipe e pro teste. Só diagnóstico/log;
     * não aparece na interface nem muda resposta.
     */
    val modelMarker: String
        get() {
            val dest = destilacaoModel
            if (dest != null &&
                ReiDestilacaoToggle.ativo()
            ) {
                return "destilacao-pronto " +
                    "docs=${dest.exampleCount} " +
                    "vocab=${dest.idf.size} " +
                    "treinoMs=${destilacaoTrainMs ?: -1}"
            }
            val v2 = v2Model
            if (v2 != null && ReiClfV2Toggle.ativo()) {
                return "clf-v2-pronto docs=${v2.exampleCount} " +
                    "vocab=${v2.idf.size} " +
                    "treinoMs=${v2TrainMs ?: -1}"
            }
            val m = corpusModel
            return if (m == null) {
                "embutido docs=$embeddedExampleCount"
            } else {
                "corpus-pronto docs=${m.exampleCount} " +
                    "vocab=${m.idf.size} " +
                    "treinoMs=${corpusTrainMs ?: -1}"
            }
        }

    /**
     * Dispara o treino do corpus em background, uma vez só, sem
     * travar a UI: [classify] segue no modelo embutido até o
     * treino de ~256 mil docs terminar e trocar o modelo ativo.
     * Falha (asset ausente/corrompido) degrada pro embutido e
     * libera uma nova tentativa na próxima chamada. Chamar onde
     * o Brain/Knowledge é criado.
     */
    fun init(context: Context) {
        if (corpusModel != null ||
            !initStarted.compareAndSet(false, true)
        ) {
            return
        }
        val appContext = context.applicationContext
        Thread({
            // Crash flutuante Galaxy A15 (2026-12-24):
            // treino de 256 mil docs nao compete com a
            // abertura da tela/home pesada; modelo
            // embutido responde enquanto isso.
            // 60s: nunca treina na abertura da conversa
            // (regressao A15 fechava ~8s apos abrir). O
            // modelo embutido responde esse tempo todo.
            runCatching { Thread.sleep(60_000) }
            // Memoria apertada: fica no embutido, sem
            // pico do corpus competindo com o app.
            val am = appContext.getSystemService(
                Context.ACTIVITY_SERVICE,
            ) as? ActivityManager
            val info = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(info)
            val runtime = Runtime.getRuntime()
            val usableFree = runtime.freeMemory() +
                (runtime.maxMemory() -
                    runtime.totalMemory())
            if (!shouldTrainCorpus(
                    info.availMem, info.lowMemory,
                    runtime.maxMemory(), usableFree,
                )
            ) {
                Log.w(TAG, "corpus pulado: memoria")
                return@Thread
            }
            val ok = runCatching {
                loadCorpus(minCorpusDocs = 200_000) {
                    sequence {
                        val reader = appContext.assets
                            .open(CORPUS_ASSET)
                            .bufferedReader(Charsets.UTF_8)
                        try {
                            yieldAll(reader.lineSequence())
                        } finally {
                            reader.close()
                        }
                    }
                }
            }.getOrDefault(false)
            // B4 juiz25: troca (ou falha) nunca mais em
            // silêncio — log interno diz qual modelo responde.
            if (ok) {
                Log.i(TAG, "corpus pronto: $modelMarker")
            } else {
                Log.w(
                    TAG,
                    "corpus falhou; segue $modelMarker",
                )
                // Sem retry no mesmo processo (A15).
            }
        }, "rei-clf-corpus").apply {
            isDaemon = true
            // Treino longo fora da main: prioridade abaixo da UI
            // pra não competir com a tela no Galaxy A15.
            priority = Thread.NORM_PRIORITY - 2
        }.start()
    }

    /**
     * Treina o corpus v2 ao ligar o toggle no reiTest, em
     * background e sem travar a UI: ate terminar, classify
     * segue no modelo atual e o rotulo diz "preparando".
     * Falha = status ERRO, atual segue, desligar/ligar tenta
     * de novo. Sem espera de 60s: foi o usuario que ligou.
     */
    fun initV2(context: Context) {
        if (v2Model != null) {
            ReiClfV2Toggle.atualizarStatus(
                ReiClfV2Status.PRONTO,
            )
            return
        }
        if (!initV2Started.compareAndSet(false, true)) {
            return
        }
        ReiClfV2Toggle.atualizarStatus(
            ReiClfV2Status.PREPARANDO,
        )
        val appContext = context.applicationContext
        Thread({
            val am = appContext.getSystemService(
                Context.ACTIVITY_SERVICE,
            ) as? ActivityManager
            val info = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(info)
            val runtime = Runtime.getRuntime()
            val usableFree = runtime.freeMemory() +
                (runtime.maxMemory() -
                    runtime.totalMemory())
            val ok = shouldTrainCorpus(
                info.availMem, info.lowMemory,
                runtime.maxMemory(), usableFree,
            ) && runCatching {
                loadCorpus(minCorpusDocs = 400_000, v2 = true) {
                    sequence {
                        for (asset in CORPUS_V2_ASSETS) {
                            val reader = appContext.assets
                                .open(asset)
                                .bufferedReader(Charsets.UTF_8)
                            try {
                                yieldAll(reader.lineSequence())
                            } finally {
                                reader.close()
                            }
                        }
                    }
                }
            }.getOrDefault(false)
            if (ok) {
                Log.i(TAG, "clf v2 pronto: $modelMarker")
                ReiClfV2Toggle.atualizarStatus(
                    ReiClfV2Status.PRONTO,
                )
            } else {
                Log.w(TAG, "clf v2 falhou; segue atual")
                initV2Started.set(false)
                ReiClfV2Toggle.atualizarStatus(
                    ReiClfV2Status.ERRO,
                )
            }
        }, "rei-clf-v2").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY - 2
        }.start()
    }

    /**
     * Treina o aluno destilado ao ligar o toggle: base
     * ativa (v2 se ligado, senao corpus atual) +
     * suplemento dificil com margem de preferencia.
     * Ate terminar, classify segue no modelo atual.
     */
    fun initDestilacao(context: Context) {
        if (destilacaoModel != null) {
            ReiDestilacaoToggle.atualizarStatus(
                ReiDestilacaoStatus.PRONTO,
            )
            return
        }
        if (!initDestilacaoStarted
                .compareAndSet(false, true)
        ) {
            return
        }
        ReiDestilacaoToggle.atualizarStatus(
            ReiDestilacaoStatus.PREPARANDO,
        )
        val appContext = context.applicationContext
        val usaV2 = ReiClfV2Toggle.ativo()
        Thread({
            val am = appContext.getSystemService(
                Context.ACTIVITY_SERVICE,
            ) as? ActivityManager
            val info = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(info)
            val runtime = Runtime.getRuntime()
            val usableFree = runtime.freeMemory() +
                (runtime.maxMemory() -
                    runtime.totalMemory())
            val ok = shouldTrainCorpus(
                info.availMem, info.lowMemory,
                runtime.maxMemory(), usableFree,
            ) && runCatching {
                loadCorpus(
                    minCorpusDocs =
                        if (usaV2) 400_000 else 200_000,
                    destilacao = true,
                ) {
                    sequence {
                        val base = if (usaV2) {
                            CORPUS_V2_ASSETS
                        } else {
                            listOf(CORPUS_ASSET)
                        }
                        for (asset in base) {
                            val reader = appContext.assets
                                .open(asset)
                                .bufferedReader(
                                    Charsets.UTF_8,
                                )
                            try {
                                yieldAll(
                                    reader.lineSequence(),
                                )
                            } finally {
                                reader.close()
                            }
                        }
                        // Suplemento por ultimo, secao de
                        // peso propria (2.0) no arquivo.
                        val reader = appContext.assets
                            .open(DESTILACAO_ASSET)
                            .bufferedReader(Charsets.UTF_8)
                        try {
                            yieldAll(reader.lineSequence())
                        } finally {
                            reader.close()
                        }
                    }
                }
            }.getOrDefault(false)
            if (ok) {
                Log.i(TAG, "destilacao pronta: $modelMarker")
                ReiDestilacaoToggle.atualizarStatus(
                    ReiDestilacaoStatus.PRONTO,
                )
            } else {
                Log.w(TAG, "destilacao falhou; segue atual")
                initDestilacaoStarted.set(false)
                ReiDestilacaoToggle.atualizarStatus(
                    ReiDestilacaoStatus.ERRO,
                )
            }
        }, "rei-clf-destilacao").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY - 2
        }.start()
    }

    /** Guarda de memoria do treino (pura, testavel). */
    internal fun shouldTrainCorpus(
        availBytes: Long,
        lowMemory: Boolean,
        maxHeapBytes: Long,
        usableFreeBytes: Long = Long.MAX_VALUE,
    ): Boolean = !lowMemory &&
        availBytes >= 512L * 1024 * 1024 &&
        maxHeapBytes >= 256L * 1024 * 1024 &&
        usableFreeBytes >= 128L * 1024 * 1024

    /**
     * Treina embutido (peso [EMBEDDED_WEIGHT]) + corpus parseado
     * de [linesProvider] e, se veio doc válido do asset, troca o
     * modelo ativo. O provider é consumido duas vezes (df, depois
     * contagens) pra não segurar 256 mil docs na memória.
     * Devolve false sem trocar nada se o asset não trouxe doc.
     */
    internal fun loadCorpus(
        minCorpusDocs: Int = 0,
        v2: Boolean = false,
        destilacao: Boolean = false,
        linesProvider: () -> Sequence<String>,
    ): Boolean {
        val startNs = System.nanoTime()
        var corpusDocs = 0
        val porIntencao = mutableMapOf<ReiIntent, Int>()
        val trained = trainWeighted {
            embeddedDocs(EMBEDDED_WEIGHT) +
                parseCorpus(linesProvider()).map { doc ->
                    corpusDocs++
                    porIntencao[doc.intent] =
                        (porIntencao[doc.intent] ?: 0) + 1
                    if (destilacao && doc.weight >= 2.0) {
                        doc.copy(
                            weight = doc.weight *
                                DESTILACAO_MARGEM,
                        )
                    } else {
                        doc
                    }
                }
        }
        if (trained.exampleCount <= embeddedExampleCount) {
            return false
        }
        // Asset truncado/quebrado nao substitui o
        // embutido: volume e todas intencoes presentes.
        if (minCorpusDocs > 0 && (
                corpusDocs < minCorpusDocs ||
                    ReiIntent.entries.any {
                        (porIntencao[it] ?: 0) <
                            minCorpusDocs / 20
                    }
                )
        ) {
            return false
        }
        // treinoMs antes do modelo: quem lê o marcador já
        // enxerga os dois consistentes.
        val trainMs =
            (System.nanoTime() - startNs) / 1_000_000
        if (destilacao) {
            destilacaoTrainMs = trainMs
            destilacaoModel = trained
        } else if (v2) {
            v2TrainMs = trainMs
            v2Model = trained
        } else {
            corpusTrainMs = trainMs
            corpusModel = trained
        }
        return true
    }

    /** Volta pro modelo embutido (isolamento de teste JVM). */
    internal fun resetForTest() {
        corpusModel = null
        corpusTrainMs = null
        initStarted.set(false)
        v2Model = null
        v2TrainMs = null
        initV2Started.set(false)
        ReiClfV2Toggle.definir(false)
        ReiClfV2Toggle.atualizarStatus(
            ReiClfV2Status.DESLIGADO,
        )
        destilacaoModel = null
        destilacaoTrainMs = null
        initDestilacaoStarted.set(false)
        ReiDestilacaoToggle.definir(false)
        ReiDestilacaoToggle.atualizarStatus(
            ReiDestilacaoStatus.DESLIGADO,
        )
    }

    /**
     * Parse do asset: seção `# peso=<double>` vale pras linhas
     * seguintes `intencao|frase` (frase pode conter `|`). Linha
     * vazia, comentário, intenção desconhecida ou frase vazia são
     * puladas — asset torto degrada, nunca derruba o Rei. Sem
     * cabeçalho antes, peso 1.0.
     */
    internal fun parseCorpus(
        lines: Sequence<String>,
    ): Sequence<WeightedExample> = sequence {
        var weight = 1.0
        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#")) {
                WEIGHT_HEADER.matchEntire(line)
                    ?.groupValues?.get(1)?.toDoubleOrNull()
                    ?.takeIf { it > 0.0 && it.isFinite() }
                    ?.let { weight = it }
                continue
            }
            val sep = line.indexOf('|')
            if (sep <= 0) continue
            val intent = INTENT_BY_ID[
                line.substring(0, sep).trim()
            ] ?: continue
            val text = line.substring(sep + 1).trim()
            if (text.isEmpty()) continue
            yield(WeightedExample(intent, text, weight))
        }
    }

    private fun embeddedDocs(
        weight: Double,
    ): Sequence<WeightedExample> =
        (EXAMPLES.entries + BATTERY_EXAMPLES.entries +
            RODADA24_EXAMPLES.entries +
            RODADA25_EXAMPLES.entries).asSequence()
            .flatMap { (intent, examples) ->
                examples.asSequence().map {
                    WeightedExample(intent, it, weight)
                }
            }

    /**
     * Classifica [raw] (cru ou já normalizado pelo Brain — a
     * normalização daqui é leve e idempotente sobre texto normalizado).
     * Nunca lança: entrada vazia/desconhecida vira OUTRO conf. 0.0.
     */
    fun classify(raw: String): ReiIntentResult =
        classifyWith(currentModel(), raw)

    /** [classify] contra um modelo dado (teste de peso). */
    internal fun classifyWith(
        m: Model,
        raw: String,
    ): ReiIntentResult {
        val tokens = normalize(raw)
        val counts = HashMap<String, Int>()
        for (f in features(tokens)) {
            if (f in m.idf) counts[f] = (counts[f] ?: 0) + 1
        }
        // pBB juiz6: cobertura = tokens conhecidos / total.
        val coverage = if (tokens.isEmpty()) 0.0 else
            tokens.count { it in m.idf }.toDouble() /
                tokens.size
        if (counts.isEmpty()) {
            return ReiIntentResult(
                ReiIntent.OUTRO, 0.0, 0.0,
                ReiIntent.entries.associateWith { 0.0 },
                coverage,
            )
        }
        // Peso TF-IDF por feature: (1 + ln tf) * idf.
        val weights = counts.mapValues { (f, n) ->
            (1.0 + ln(n.toDouble())) * m.idf.getValue(f)
        }
        val weightSum = weights.values.sum()
        // Score médio ponderado (não soma crua): sem isso o softmax
        // satura em ~1.0 até nos erros e o limiar perde o sentido.
        val rawScores = ReiIntent.entries.associateWith { intent ->
            var s = 0.5 * m.logPrior.getValue(intent)
            val lp = m.logProb.getValue(intent)
            val fallback = m.defaultLogProb.getValue(intent)
            for ((f, w) in weights) {
                s += w * (lp[f] ?: fallback) / weightSum
            }
            s
        }
        val max = rawScores.values.max()
        val exps = rawScores.mapValues { exp(it.value - max) }
        val z = exps.values.sum()
        val probs = exps.mapValues { it.value / z }
        val ranked = probs.entries.sortedByDescending { it.value }
        return ReiIntentResult(
            intent = ranked[0].key,
            confidence = ranked[0].value,
            margin = ranked[0].value - ranked[1].value,
            scores = probs,
            coverage = coverage,
        )
    }

    /** Intenção só quando confiante; senão null (= regras atuais). */
    fun classifyOrNull(raw: String): ReiIntent? =
        classify(raw).takeIf { it.isConfident }?.intent

    /**
     * Treino ponderado exato: df, n, contagens e prior escalados
     * pelo peso de cada doc (peso inteiro k == repetir o doc k
     * vezes; peso 0.1 = corpus sintético contando um décimo).
     * Duas passadas sobre [docsProvider] — df/idf, depois
     * contagens — sem materializar os docs: com o corpus são
     * ~256 mil frases e segurar todas as features na RAM é o
     * custo que não vale pagar num Galaxy A15.
     */
    internal fun trainWeighted(
        docsProvider: () -> Sequence<WeightedExample>,
    ): Model {
        // Uma passada so: df + contagens brutas por
        // intencao sao estatisticas suficientes; idf
        // entra depois, multiplicando no lugar. Antes
        // eram duas passadas (512 mil docs parseados).
        var nWeighted = 0.0
        var docCount = 0
        val df = HashMap<String, Double>()
        val canonical = HashMap<String, String>()
        val counts = ReiIntent.entries.associateWith {
            HashMap<String, Double>()
        }
        val docCounts = ReiIntent.entries.associateWith { 0.0 }
            .toMutableMap()
        for (doc in docsProvider()) {
            nWeighted += doc.weight
            docCount++
            docCounts[doc.intent] =
                docCounts.getValue(doc.intent) + doc.weight
            val perFeature = HashMap<String, Int>()
            for (f in features(normalize(doc.text))) {
                perFeature[f] = (perFeature[f] ?: 0) + 1
            }
            val classCounts = counts.getValue(doc.intent)
            for ((f, c) in perFeature) {
                val key = canonical.getOrPut(f) { f }
                df[key] = (df[key] ?: 0.0) + doc.weight
                classCounts[key] =
                    (classCounts[key] ?: 0.0) +
                        doc.weight * (1.0 + ln(c.toDouble()))
            }
        }
        canonical.clear()
        // Poda feature rara de corpus sintetico
        // (df <= 0.1: uma ocorrencia peso baixo):
        // vocabulario e RAM caem sem tocar embutido.
        val raras = df.entries
            .filter { it.value <= 0.1 }
            .map { it.key }
        for (f in raras) df.remove(f)
        if (raras.isNotEmpty()) {
            val raraSet = raras.toHashSet()
            for (map in counts.values) {
                map.keys.removeAll(raraSet)
            }
        }
        for (e in df.entries) {
            e.setValue(
                ln((1.0 + nWeighted) / (1.0 + e.value)) + 1.0,
            )
        }
        val idf: Map<String, Double> = df
        val vocab = df.size
        val totals = ReiIntent.entries.associateWith { 0.0 }
            .toMutableMap()
        for ((intent, map) in counts) {
            var total = 0.0
            for (e in map.entries) {
                val w = e.value * idf.getValue(e.key)
                e.setValue(w)
                total += w
            }
            totals[intent] = total
        }
        val logProb = ReiIntent.entries.associateWith { intent ->
            val denom = totals.getValue(intent) + ALPHA * vocab
            val map = counts.getValue(intent)
            for (e in map.entries) {
                e.setValue(ln((e.value + ALPHA) / denom))
            }
            map as Map<String, Double>
        }
        val defaultLogProb = ReiIntent.entries.associateWith { intent ->
            ln(ALPHA / (totals.getValue(intent) + ALPHA * vocab))
        }
        val logPrior = ReiIntent.entries.associateWith { intent ->
            ln(docCounts.getValue(intent) / nWeighted)
        }
        return Model(
            idf, logProb, defaultLogProb, logPrior, docCount,
        )
    }

    private fun features(tokens: List<String>): List<String> {
        if (tokens.isEmpty()) return emptyList()
        val out = ArrayList<String>(tokens.size * 2)
        out += tokens
        for (i in 0 until tokens.size - 1) {
            out += tokens[i] + " " + tokens[i + 1]
        }
        // Rodada24: forma, nao tema (peso x2). "quantos eu ja
        // vi" (memoria) x "quantos episodios tem" (factual)
        // compartilham o esqueleto; o marcador pessoal como
        // unidade e o que separa.
        val shapes = shapeFeatures(tokens)
        out += shapes
        out += shapes
        return out
    }

    private fun shapeFeatures(tokens: List<String>): List<String> {
        val s = tokens.toSet()
        val out = ArrayList<String>()
        // Rodada25: forma-capacidade modal+infinitivo manda
        // sobre tema (suprime shapes tematicas, x4 total).
        fun infinitivo(t: String) = t != "ser" &&
            ((t.length >= 4 && (t.endsWith("ar") ||
                t.endsWith("er") || t.endsWith("ir"))) ||
                t in setOf("ler", "ver", "por", "dar", "ir"))
        var formaCap = false
        for (i in tokens.indices) {
            val t = tokens[i]
            val prox = tokens.drop(i + 1).take(3)
            if (t in setOf("consegue", "consiga", "conseguir",
                    "capaz") && prox.any { infinitivo(it) }
            ) formaCap = true
            if (t == "da" && prox.take(2) ==
                listOf("conta", "de")
            ) formaCap = true
            if (t in setOf("voce", "tu") &&
                prox.firstOrNull() in setOf("pode", "sabe") &&
                prox.drop(1).any { infinitivo(it) }
            ) formaCap = true
            if (i == 0 && t in setOf("sabe", "pode") &&
                prox.any { infinitivo(it) }
            ) formaCap = true
            if (t == "da" && prox.firstOrNull() == "para" &&
                prox.any { it in setOf("voce", "tu", "te") } &&
                prox.any { infinitivo(it) }
            ) formaCap = true
            if (t == "tem" && prox.firstOrNull() == "como" &&
                prox.any { it in setOf("voce", "tu") } &&
                prox.any { infinitivo(it) }
            ) formaCap = true
        }
        if (formaCap) {
            // Forma capacidade x tema comunidade e ambiguo
            // ("consegue ver as reviews"): a forma segue
            // vencendo o argmax, mas a marca tematica entra
            // junto pra margem nao virar confianca indevida
            // e a regra atual decidir (classifyOrNull null).
            return if (s.any { it in COMUNIDADE_MARCA }) {
                listOf(
                    "__forma_capacidade__",
                    "__forma_capacidade__",
                    "__marca_comunidade__",
                )
            } else {
                listOf(
                    "__forma_capacidade__",
                    "__forma_capacidade__",
                )
            }
        }
        val pessoal = s.any { it in PESSOAL }
        if (pessoal && s.any { it in HISTORICO }) {
            out += "__pessoal_historico__"
        }
        if ("ja" in s && s.any { it in CONSUMO }) {
            out += "__ja_consumi__"
        }
        if (s.any { it in POSSESSIVO } &&
            s.any { it in COLECAO }
        ) {
            out += "__minha_colecao__"
        }
        if (s.any { it in COMUNIDADE_MARCA }) {
            out += "__marca_comunidade__"
        }
        if (!pessoal && s.any { it in OBRA }) {
            out += "__fato_da_obra__"
        }
        // "mais ou menos" avaliativo e opiniao ("esse
        // anime e mais ou menos"); aproximacao de
        // quantidade ("quantos episodios, mais ou menos")
        // nao e, dai a guarda quant*/obra.
        var hedgeAvaliativo = false
        for (i in 0 until tokens.size - 2) {
            if (tokens[i] == "mais" &&
                tokens[i + 1] == "ou" &&
                tokens[i + 2] == "menos"
            ) {
                hedgeAvaliativo = true
                break
            }
        }
        if (hedgeAvaliativo &&
            tokens.none { it.startsWith("quant") } &&
            s.none { it in OBRA }
        ) {
            out += "__marca_opiniao__"
        } else if (("voce" in s && "acha" in s) ||
            "opiniao" in s ||
            ("vale" in s && "pena" in s)
        ) {
            out += "__marca_opiniao__"
        }
        // "onde eu acho/vejo/encontro ..." e navegacao
        // no app, nao historico pessoal: sem a marca, o
        // __pessoal_historico__ de "que ja vi" puxava pra
        // memoria. "eu ja vi esse" (sem onde) segue memoria.
        if (tokens.firstOrNull() == "onde" &&
            tokens.drop(1).take(3)
                .any { it in NAVEGACAO_APP }
        ) {
            out += "__marca_ajuda_app__"
        }
        return out
    }

    private val PESSOAL = setOf(
        "eu", "meu", "minha", "meus", "minhas", "comigo",
    )
    private val HISTORICO = setOf(
        "vi", "assisti", "assistindo", "terminei", "terminado",
        "comecei", "favoritei", "favoritos", "salvei", "salvo",
        "salvos", "parei", "historico", "biblioteca", "colecao",
        "lista", "progresso", "abandonei", "gosto", "curto",
        "odeio", "prefiro", "visto", "li",
    )
    private val CONSUMO = setOf(
        "vi", "assisti", "terminei", "comecei", "favoritei",
        "fechei", "li",
    )
    private val POSSESSIVO = setOf(
        "minha", "meu", "meus", "minhas",
    )
    private val COLECAO = setOf(
        "biblioteca", "lista", "favoritos", "salvos",
        "historico", "colecao",
    )
    private val COMUNIDADE_MARCA = setOf(
        "galera", "comunidade", "pessoal", "fandom", "forum",
        "publico", "fas", "avaliacoes", "reviews", "discussao",
        "comentarios", "povo",
    )
    private val OBRA = setOf(
        "episodios", "temporadas", "capitulos", "volumes",
        "autor", "estudio", "sinopse", "ano", "estreou",
        "lancou", "dublagem", "abertura",
    )
    private val NAVEGACAO_APP = setOf(
        "acho", "vejo", "encontro",
    )

    /** Normalização leve: caixa, acento, pontuação, alongamento
     * ("muitooo" -> "muito", "kkkk" fica) e gíria fechada. Correção
     * de typo de intenção continua sendo do ReiIaFuzzy/Brain.
     * Caminho rápido manual (sem Normalizer/regex) equivalente ao
     * lento em todo o corpus de 256 mil frases — o treino em
     * background normaliza cada doc duas vezes e o Normalizer era
     * o custo dominante. Caractere fora do Latin-1 (ex.: título
     * japonês) cai no caminho lento original. */
    private fun normalize(raw: String): List<String> {
        if (raw.any { it.code > 255 }) return normalizeSlow(raw)
        val sb = StringBuilder(raw.length)
        for (ch0 in raw) {
            val ch = ch0.lowercaseChar()
            sb.append(
                when {
                    ch in 'a'..'z' || ch in '0'..'9' -> ch
                    ch in 'à'..'å' -> 'a'
                    ch == 'ç' -> 'c'
                    ch in 'è'..'ë' -> 'e'
                    ch in 'ì'..'ï' -> 'i'
                    ch == 'ñ' -> 'n'
                    ch in 'ò'..'ö' -> 'o'
                    ch in 'ù'..'ü' -> 'u'
                    ch == 'ý' || ch == 'ÿ' -> 'y'
                    else -> ' '
                },
            )
        }
        val tokens = ArrayList<String>()
        for (token in sb.toString().split(" ")) {
            if (token.isBlank()) continue
            val collapsed = collapseRuns(token)
            val expanded = SLANG[collapsed] ?: collapsed
            tokens += expanded.split(" ")
        }
        return tokens
    }

    /** Alongamento: corrida de 3+ iguais vira 1 ("muitooo" ->
     * "muito"), exceto k, que vira "kkk" (risada continua sinal). */
    private fun collapseRuns(token: String): String {
        var hasRun = false
        var run = 1
        for (i in 1 until token.length) {
            run = if (token[i] == token[i - 1]) run + 1 else 1
            if (run >= 3) {
                hasRun = true
                break
            }
        }
        if (!hasRun) return token
        val sb = StringBuilder(token.length)
        var i = 0
        while (i < token.length) {
            var j = i
            while (j < token.length && token[j] == token[i]) j++
            val n = j - i
            when {
                n >= 3 && token[i] == 'k' -> sb.append("kkk")
                n >= 3 -> sb.append(token[i])
                else -> repeat(n) { sb.append(token[i]) }
            }
            i = j
        }
        return sb.toString()
    }

    private fun normalizeSlow(raw: String): List<String> {
        val lowered = Normalizer.normalize(
            raw.lowercase(), Normalizer.Form.NFD,
        ).replace(DIACRITICS, "")
        val cleaned = lowered
            .replace(NON_ALNUM, " ")
            .replace(ELONGATION) { match ->
                if (match.groupValues[1] == "k") "kkk"
                else match.groupValues[1]
            }
        val tokens = ArrayList<String>()
        for (token in cleaned.split(" ")) {
            if (token.isBlank()) continue
            val expanded = SLANG[token] ?: token
            tokens += expanded.split(" ")
        }
        return tokens
    }
}
