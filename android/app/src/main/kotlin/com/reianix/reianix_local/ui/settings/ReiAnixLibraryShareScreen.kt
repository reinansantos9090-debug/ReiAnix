package com.reianix.reianix_local.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reianix.reianix_local.player.tv.ReiAnixLibraryShareService

@Composable
internal fun ReiAnixLibraryShareScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state by ReiAnixLibraryShareService.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState())) {
        SettingsHeader("Rede","",onBack)
        Row(Modifier.fillMaxWidth().padding(20.dp),verticalAlignment = Alignment.CenterVertically) {
            Text("Compartilhar biblioteca",Modifier.weight(1f),style = MaterialTheme.typography.bodyLarge)
            Switch(checked = state.enabled,onCheckedChange = {
                if(it) ReiAnixLibraryShareService.start(context) else ReiAnixLibraryShareService.stop(context)
            })
        }
        HorizontalDivider()
        Text("Wi-Fi ou Roteador Wi-Fi do celular",Modifier.padding(horizontal=20.dp,vertical=12.dp),style=MaterialTheme.typography.titleSmall)
        Text("Ative o Roteador Wi-Fi nas configurações do Android e conecte a Roku a ele. A reprodução dos vídeos locais não usa a franquia de dados.",Modifier.padding(horizontal=20.dp),style=MaterialTheme.typography.bodySmall)
        val paired=state.pairedName ?: ReiAnixLibraryShareService.pairedName(context)
        if(paired!=null) {
            Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                Text("TV vinculada: $paired",Modifier.weight(1f))
                TextButton(onClick={ReiAnixLibraryShareService.revoke(context)}) { Text("Desvincular") }
            }
        }
        if(state.enabled) {
            Text(if(state.hotspot) "Conexão: Roteador Wi-Fi" else "Conexão: rede local",Modifier.padding(horizontal=20.dp,vertical=8.dp))
            Text("Dispositivos encontrados",Modifier.padding(20.dp),style=MaterialTheme.typography.titleSmall)
            if(state.devices.isEmpty()) Text("Abra o ReiAnix na Roku ou Android TV e escolha conectar ao celular. Use a mesma rede Wi-Fi ou o roteador do celular.",Modifier.padding(horizontal=20.dp,vertical=8.dp))
            for(device in state.devices) {
                Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
                    Icon(Icons.Filled.Tv,null,Modifier.size(32.dp))
                    Column(Modifier.weight(1f).padding(horizontal=16.dp)) {
                        Text(device.name)
                        Text(if(state.connected == device.address) "Conectado" else "Disponível para conectar",style=MaterialTheme.typography.bodySmall)
                    }
                    Button(onClick={ ReiAnixLibraryShareService.approve(context,device.address) },enabled=state.connected != device.address) {
                        Text(if(state.connected == device.address) "Conectado" else "Conectar")
                    }
                }
            }
            state.code?.let {
                Text("Código de pareamento",Modifier.padding(start=20.dp,top=16.dp))
                Text(it,Modifier.padding(horizontal=20.dp,vertical=8.dp),style=MaterialTheme.typography.headlineLarge)
                Text("Digite o código na TV em até 2 minutos.",Modifier.padding(horizontal=20.dp))
            }
        }
        state.error?.let { Text(it,Modifier.padding(20.dp),color=MaterialTheme.colorScheme.error) }
        Text("Compartilhe somente em uma rede Wi-Fi privada. A TV acessa os arquivos sem copiá-los. Desative para encerrar a conexão; o vínculo fica salvo. Serviços externos e a própria Roku ainda podem usar internet.",Modifier.padding(20.dp),style=MaterialTheme.typography.bodySmall)
    }
}
