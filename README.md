# Nuvio Smart Plus

Aplicativo de demonstração para Google TV e Android TV, criado em Kotlin com Jetpack Compose para TV. O catálogo traz três títulos fictícios com capas estáticas originais. Todos abrem a mesma animação de paisagens de 30 segundos no player Media3.

O pacote é `com.nuviosmartplus.tv`. Antes de instalar, confirme que o pacote do NuvioTV Plus existente é diferente. O app leva o vídeo no próprio APK e funciona offline. As capas, o ícone, o vídeo e o áudio sintetizado foram criados para este projeto e podem ser distribuídos com ele. O vídeo usa H.264 e AAC-LC em 720p.

## Compilar o APK de debug

Instale o JDK 17 e, pelo SDK Manager do Android Studio, a plataforma Android 35, o Android SDK Build-Tools 35.0.0 e o Android SDK Platform-Tools. O app requer Android 6.0 (API 23) ou superior em um dispositivo Android TV. Se estiver usando o terminal, defina `JAVA_HOME` para o JDK 17 e `ANDROID_HOME` para o diretório do SDK.

A partir da raiz do repositório, rode o Gradle Wrapper. A primeira compilação precisa de acesso à internet para baixar o Gradle e as dependências.

```sh
./gradlew :app:assembleDebug :app:lintDebug
```

No Windows, use `gradlew.bat` em vez de `./gradlew`. O APK fica em `app/build/outputs/apk/debug/app-debug.apk`. O APK é compilado exclusivamente para `armeabi-v7a` (ARMv7, 32 bits), incluindo a biblioteca nativa do AndroidX.

## Instalar na TCL P755

1. Na TV, habilite as opções do desenvolvedor. No Google TV, abra **Configurações → Sistema → Sobre** e pressione **OK** repetidamente sobre a compilação do sistema até a TV confirmar. Os nomes dos menus variam conforme o firmware.
2. Ative a depuração nas opções do desenvolvedor e conecte o computador e a TV à mesma rede. Se a TV oferecer **Depuração sem fio** com pareamento, use `adb pair IP:PORTA_DE_PAREAMENTO` e digite o código exibido na TV. Em seguida, use `adb connect IP:PORTA_DE_CONEXAO` com a porta de conexão exibida na tela principal de depuração. Se o firmware oferecer **Depuração de rede**, use o endereço e a porta indicados nessa opção.
3. Confirme que a TV aparece como `device` em `adb devices`. Substitua `SERIAL_DA_TV` pelo identificador listado e instale:

   ```sh
   adb -s SERIAL_DA_TV install -r app/build/outputs/apk/debug/app-debug.apk
   ```

4. No Google TV, abra **Apps → Seus apps → Nuvio Smart Plus**. Para um teste mais rápido sem passar pelo menu, use `adb -s SERIAL_DA_TV shell am start -n com.nuviosmartplus.tv/.MainActivity`.

O APK de debug usa a chave da máquina que o compilou. Para atualizar uma instalação com `adb install -r`, use um APK assinado com a mesma chave.

## Roteiro de teste com o controle

1. Abra o app pela lista de aplicativos. Confirme que **Horizonte Polar** recebe o foco inicial. Mova o foco para **Mar de Areia** com a seta para a direita e confira a moldura, a cor e o aumento do cartão.
2. Pressione **OK**. Confira o título na tela de detalhes e o foco em **Reproduzir demonstração**. Pressione **OK** novamente. O vídeo deve começar sozinho.
3. Confira imagem, som e fluidez. Teste **OK** para pausar e retomar. Use as setas para mover o foco até **−10 s** e **+10 s** e confirme com **OK**. Depois do fim do vídeo, **Rever** inicia a reprodução novamente.
4. Pressione **Voltar** no controle. A tela de detalhes deve retornar com o foco em **Reproduzir demonstração**. Pressione **Voltar** outra vez e confirme que o catálogo devolve o foco a **Mar de Areia**. Repita com **Litoral Silencioso**.
5. Para validar a instalação lado a lado, confirme que **Nuvio Smart Plus** e **NuvioTV Plus** aparecem como aplicativos separados e que ambos abrem normalmente.
