# ReiAnix: desempenho de navegação — 2026-11-23

Escopo aprovado: técnicas **1, 2, 3, 4, 6, 7, 8, 10, 11, 13, 15, 16, 17**.
PR #428 foi rejeitada por piorar o desempenho: **não** reintroduzir seu
cálculo de thumbnails com `snapshotFlow` e **não** usar fade puro global.

## Mudanças implementadas / preservadas

| Técnica | Estratégia no ReiAnix |
|---|---|
| 1. Animações por tela | Motion policy direciona Detalhes locais/AniList para configurações próprias; restantes mantêm a animação original |
| 2. Não animar destino sem mudança | Ignora seleção repetida da mesma aba; `NavHost` suprime animação para a mesma entrada |
| 3. Entrar/Voltar | Especificações distintas de pop e forward preservam fade + escala |
| 4. Overrides por destino | `ReiAnixRouteAnimation` mantém mapeamento centralizado para detalhes/standard/none |
| 6. `graphicsLayer` | Preserva animação de abas internas e aplica microescala da barra apenas no desenho |
| 7. Evitar remeasure por frame | Barra inferior deixa de executar `expandVertically/shrinkVertically` durante a troca do `Scaffold`; libera espaço de detalhes imediatamente |
| 8. Springs | Microescala de ícones da barra inferior utiliza spring sem modificar tamanho/posicionamento de layout |
| 10. Identidade por tela | Mantém IDs por entrada do `NavHostController`; detalhe de recomendação continua a criar nova entrada |
| 11. Estado preservado por tela | Mantém `rememberSaveable`, `NavBackStackEntry`, `LazyListState.Saver` e ViewModels existentes |
| 13. Histórico por aba | Mantém `restoreState/saveState` nas abas principais; sem migração de Navigation Compose 2 para Navigation 3 |
| 15. Estados derivados | O shell deriva apenas rota/origem da entrada; trocar anime dentro de mesma rota não deve invalidar esses observadores |
| 16. JankStats | Registro de frames com identificador de rota, opt-in via propriedade `log.tag.ReiAnixJank` |
| 17. Macrobenchmark | Módulo `macrobenchmark` isolado, apenas para execução **manual em dispositivo real** com Biblioteca populada; não é acionado por workflows |

## Habilitar medição sem afetar o uso cotidiano

Em um dispositivo Android autorizado, antes de abrir o app:

```bash
adb shell setprop log.tag.ReiAnixJank DEBUG
adb shell am force-stop com.reianix.app
adb logcat -s ReiAnixJank:D
```

Apenas frames considerados *janky* pelo sistema serão registrados com estado
de rota quando disponível; não salvar relatórios silenciosamente nem enviar
métricas pela rede.

Para desabilitar:

```bash
adb shell setprop log.tag.ReiAnixJank INFO
adb shell am force-stop com.reianix.app
```

## Macrobenchmark em aparelho físico

Conecte somente o aparelho físico de testes. Use Android 14 (API 34) ou
superior para redefinir a compilação ART sem reinstalar o aplicativo.
Instale a variante `benchmark` e, no aparelho, conclua a configuração da
biblioteca local. Essa variante tem o mesmo ID de pacote e uma chave local, por
isso use um aparelho de testes sem uma instalação do release oficial. A
biblioteca deve conter animes locais com episódios e capas e fornecer várias
telas de rolagem tanto na Home quanto na Biblioteca. Aguarde o fim da leitura
inicial antes de medir.

```bash
adb devices -l
gradle -p android :app:installBenchmark
gradle -p android :macrobenchmark:connectedBenchmarkAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.enabledRules=Macrobenchmark
```

Os cenários medem rolagem na Home, rolagem na Biblioteca, Biblioteca →
Detalhes → Voltar e oito idas e voltas entre Home e Biblioteca no mesmo
processo. As rolagens usam quatro gestos com tempo para carregar itens recém
visíveis. Compare `frameDurationCpuMs`, `frameOverrunMs` (p50, p90, p95 e p99)
e `frameCount` nos relatórios JSON e nos traces do Perfetto em
`android/macrobenchmark/build/outputs/connected_android_test_additional_output/`.
Compare as versões no mesmo aparelho, com o mesmo conteúdo, resolução,
taxa de atualização, estado inicial do cache e modo de energia.

Para acompanhar memória, faça uma passagem manual no mesmo processo. Registre
`adb shell dumpsys meminfo com.reianix.app` após abrir a Home, após rolar as
duas telas e após repetir a troca de abas e a abertura de Detalhes. Guarde os
valores de PSS e as condições de cada amostra junto dos traces.

## Gerar o Baseline Profile em aparelho físico

Use a mesma biblioteca preparada. Execute somente o coletor abaixo. A opção
`reianixEnableR8=false` mantém os nomes de classes e métodos que o AGP usará
para converter o perfil do aplicativo.

```bash
gradle -p android :macrobenchmark:connectedBenchmarkAndroidTest \
  -PreianixEnableR8=false \
  -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.enabledRules=BaselineProfile
```

Após a coleta bem-sucedida, procure `reianix-baseline-prof.txt` em
`android/macrobenchmark/build/outputs/connected_android_test_additional_output/`.
Revise as regras coletadas e copie o arquivo para
`android/app/src/main/baseline-prof.txt`, o caminho que o AGP 8.9.1 lê no
build normal do aplicativo. Volte ao build com R8 padrão para validar o
empacotamento em `assets/dexopt/baseline.prof` e repetir o Macrobenchmark com
o perfil presente. Registre o SHA, modelo, API, dados e métricas das medições.
O perfil de navegação e rolagem ainda depende de uma coleta física bem-sucedida.
[Documentação Android sobre Baseline Profiles manuais](https://developer.android.com/topic/performance/baselineprofiles/manually-create-measure)

## Riscos e verificações

- A barra inferior deixa de animar **a altura**; o efeito do próprio NavHost
  continua. Verificar que não existe salto, barra preta ou sobreposição.
- Detalhes mantêm fade+scale com amplitudes menores (0.97/0.985 no retorno);
  nunca aplicar o fade puro da PR rejeitada.
- Verificar **Voltar** em recomendações: anime A -> B -> C -> B -> A -> Biblioteca,
  e preservação de scroll/temporadas nas abas.
- Identidades, player, fontes, capas e tempo inicial dos metadados não mudam.
- Build de APK não demonstra ganho real. Sem comparar métricas físicas, não
  podemos declarar melhorias percentuais de FPS ou ausência total de travadas.
