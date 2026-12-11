# Nuvio Smart Plus

Aplicativo para Google TV e Android TV desenvolvido em Kotlin, Compose para TV e Media3. A TV de referência é a TCL P755. O pacote `com.nuviosmartplus.tv` é exclusivo para `armeabi-v7a` (ARMv7, 32 bits).

## Acesso e reprodução

- Entre com e-mail e senha de uma conta Nuvio existente. A sessão fica criptografada no dispositivo pelo Android Keystore. O app consulta perfis e addons ativos pela [API pública Nuvio](https://nuvio.tv/docs/server-api), em leitura. Perfis com PIN exigem suporte público para desbloqueio em uma versão futura.
- Selecione um perfil. As fileiras dos addons aparecem conforme os catálogos respondem. Ao abrir um título, a tela consulta os addons compatíveis com o conteúdo. Para séries, selecione um episódio.
- Escolha uma fonte de reprodução direta. O player interno Media3/ExoPlayer usa os decodificadores da TV e aceita MP4 e HLS via HTTPS e legendas WebVTT ou SRT fornecidas por addons. O recurso depende das fontes e codecs disponíveis. Fontes externas, torrents, HTTP sem TLS, DRM e fontes que exigem cabeçalhos privados ficam fora desta versão.
- Use **Abrir demonstração** na tela de entrada para testar sem conta e sem internet. A demonstração inclui três títulos fictícios e um vídeo com áudio original em H.264/AAC-LC, 720p.

## Compilar, assinar e distribuir pelo GitHub

O workflow **Android TV ARMv7** compila a partir do commit no GitHub Actions com JDK 17, Android SDK 35 e Gradle Wrapper. Cada alteração em `feature/**` ou `main` executa os testes unitários e o lint e verifica o APK de release. Inicie uma pré-release com uma tag `v*-tcl-test*` ou com uma branch `release/v*-tcl-test*`. Ao usar a branch de entrega, o Actions cria a tag depois de assinar e verificar o APK.

No canal de teste, configure os segredos de repositório `SMART_PLUS_KEYSTORE_BASE64`, `SMART_PLUS_KEYSTORE_PASSWORD`, `SMART_PLUS_KEY_ALIAS` e `SMART_PLUS_KEY_PASSWORD` no GitHub Actions e a variável `SMART_PLUS_SIGNING_CERT_SHA256` com o SHA-256 do certificado de assinatura. Guarde o keystore e as senhas fora do repositório. O APK de demonstração anterior só pode receber atualização direta por um APK assinado com o mesmo certificado.

Depois dos testes, inicie a pré-release a partir do commit verificado. O Actions assina o APK, confere o certificado e a ABI, compara o SHA-256 do arquivo enviado e publica a pré-release. [GitHub Actions](https://github.com/maurotrindade77/Nuvio-Smart-Plus/actions) · [Releases](https://github.com/maurotrindade77/Nuvio-Smart-Plus/releases)

## Instalar e testar na TCL P755

1. Baixe o APK assinado na pré-release. Confira a compatibilidade da TV executando `adb shell getprop ro.product.cpu.abilist32` após conectar a TV ao ADB.
2. Para conectar por ADB, ative a depuração nas opções de desenvolvedor da TV. Se a TV oferecer depuração sem fio com pareamento, use `adb pair IP:PORTA_DE_PAREAMENTO` e o código mostrado. Conecte com `adb connect IP:PORTA_DE_CONEXAO`. Os menus e portas dependem do firmware.
3. Instale com `adb -s SERIAL_DA_TV install -r NOME_DO_APK.apk`, usando o identificador exibido em `adb devices`.
4. Abra o app no menu do Google TV. Confira a digitação de e-mail e senha com o controle, a escolha do perfil e a abertura de um título de um addon autorizado.
5. Teste MP4 e HLS, confirmando imagem e som. Teste pausa, avanço/retrocesso, legendas quando disponíveis e escolha de outra fonte após um erro. Pressione **Voltar** até o catálogo e confirme o retorno ao cartão selecionado.
6. Reabra o app e confira se a sessão retorna. Saia da conta e entre com outra conta de teste para confirmar que os catálogos correspondem à seleção. Com a rede desligada, confirme a reprodução pela demonstração.
