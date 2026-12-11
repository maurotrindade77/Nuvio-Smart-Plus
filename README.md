# Nuvio Smart Plus

Aplicativo para Google TV e Android TV em Kotlin, Compose para TV e Media3. A TV de referência é a TCL P755. O pacote `com.nuviosmartplus.tv` é exclusivo para `armeabi-v7a` (ARMv7, 32 bits).

## Acesso e reprodução

- Entre com e-mail e senha de uma conta existente pela [API pública Nuvio](https://nuvio.tv/docs/server-api). O app guarda a sessão criptografada no Android Keystore e consulta perfis e addons ativos em leitura. Perfis com PIN aparecem na lista e aguardam suporte público para desbloqueio.
- Selecione um perfil. As fileiras dos addons aparecem conforme os catálogos respondem. Abra um título e, para séries, escolha um episódio. Pressione **Voltar** no player para retornar à fonte selecionada e volte ao catálogo para recuperar o foco no cartão.
- O player interno Media3/ExoPlayer aceita MP4 e HLS por HTTPS com os decodificadores do dispositivo. Para HLS, a fonte deve incluir uma URL `.m3u8` ou declarar o tipo MIME HLS. Legendas fornecidas pelos addons em WebVTT e SRT também usam HTTPS. Fontes externas, torrents, DRM, catálogos com filtros obrigatórios e o suporte a cabeçalhos de proxy além de `User-Agent` ficam para uma etapa futura.
- **Abrir demonstração** funciona na tela de entrada e na seleção de perfil, inclusive offline. São três títulos fictícios com um vídeo local de 30 segundos em H.264/AAC com áudio original.

## Compilar e publicar no GitHub

O workflow **Android TV ARMv7** usa JDK 17, Android SDK 35 e o Gradle Wrapper. O push em `feature/**` ou `main` compila o APK de release, roda testes unitários e lint, e verifica a biblioteca nativa ARMv7. A validação de revisão funciona sem credenciais de assinatura.

Para uma pré-release, faça push de uma branch `release/vX.Y.Z-tcl-test.N` apontando para o commit aprovado. O Actions assina com a identidade configurada, verifica o certificado, o pacote e a ABI, e só então cria a tag se ela ainda não existir. O workflow baixa o APK do rascunho para conferir o SHA-256 antes de publicar e confere o mesmo hash pelo link público. A pré-release e o resumo do Actions registram o commit, o hash e o link do APK. Se o run falhar por falta de Secrets, configure os valores e use **Re-run all jobs** na mesma execução. [GitHub Actions](https://github.com/maurotrindade77/Nuvio-Smart-Plus/actions) · [Releases](https://github.com/maurotrindade77/Nuvio-Smart-Plus/releases)

### Primeira chave do canal de testes

Faça a criação na sua máquina, com o JDK e o GitHub CLI autenticado numa conta com acesso para administrar Secrets do repositório. O exemplo usa Bash. Os comandos pedem as senhas interativamente. Execute fora de um diretório Git, sem gravar a sessão do terminal.

```sh
umask 077
keytool -genkeypair -keystore smart-plus-test.jks -storetype JKS \
  -alias smart-plus-test -keyalg RSA -keysize 3072 -validity 10000 \
  -dname 'CN=Nuvio Smart Plus Test Channel'

repo=maurotrindade77/Nuvio-Smart-Plus
set -o pipefail
base64 < smart-plus-test.jks | tr -d '\r\n' | gh secret set SMART_PLUS_KEYSTORE_BASE64 -R "$repo"
gh secret set SMART_PLUS_KEYSTORE_PASSWORD -R "$repo"
gh secret set SMART_PLUS_KEY_ALIAS -R "$repo"
gh secret set SMART_PLUS_KEY_PASSWORD -R "$repo"
```

Ao cadastrar `SMART_PLUS_KEY_ALIAS`, digite `smart-plus-test`. Se escolheu a mesma senha para a chave e o keystore, cadastre-a nos dois campos de senha. Você também pode cadastrar os valores em **Settings → Secrets and variables → Actions**. Mantenha a cópia principal e uma cópia de recuperação do keystore em armazenamento criptografado sob seu controle. Guarde as senhas em um gerenciador de senhas e confirme que consegue abrir a cópia com `keytool -list` antes de depender dela para atualizações.

Calcule a impressão digital pública do certificado e cadastre somente o número hexadecimal na variável de Actions `SMART_PLUS_SIGNING_CERT_SHA256`.

```sh
keytool -exportcert -keystore smart-plus-test.jks -alias smart-plus-test | shasum -a 256
gh variable set SMART_PLUS_SIGNING_CERT_SHA256 -R "$repo"
```

O APK anterior de debug foi assinado com uma chave diferente. Na primeira instalação pelo canal permanente, desinstale o pacote `com.nuviosmartplus.tv` da TV e instale o novo APK. A desinstalação remove os dados locais do Smart Plus. As próximas versões assinadas com a mesma chave poderão ser instaladas com `adb install -r`. A senha, o keystore e sua representação Base64 são privados. [Configurações de Secrets e variáveis](https://github.com/maurotrindade77/Nuvio-Smart-Plus/settings/secrets/actions)

## Instalar e testar na TCL P755

1. Ative a depuração nas opções do desenvolvedor. Se a TV oferecer depuração sem fio com pareamento, use `adb pair IP:PORTA_DE_PAREAMENTO` e o código mostrado na TV, seguido de `adb connect IP:PORTA_DE_CONEXAO`. Identifique a TV com `adb devices` e confirme que `adb -s SERIAL_DA_TV shell getprop ro.product.cpu.abilist32` inclui `armeabi-v7a`.
2. Baixe o APK assinado da pré-release. Na primeira migração do APK de debug, remova apenas o Smart Plus na TV. Instale com `adb -s SERIAL_DA_TV install -r NOME_DO_APK.apk` e abra pelo menu do Google TV.
3. Com o controle e o teclado da TV, entre numa conta de teste com perfil sem PIN e addons ativos que ofereçam fontes autorizadas. Confira os perfis, a troca de perfil e os títulos dos addons correspondentes.
4. Abra um título e teste uma fonte MP4 e uma HLS, validando imagem, som e controles no player interno. Confira a escolha de outra fonte após um erro e, quando disponíveis, episódios e legendas. Volte ao catálogo e verifique se o mesmo cartão recebe foco.
5. Reabra o app e confira se a sessão retorna. Saia da conta e confirme o retorno à tela de entrada. Desative a rede e teste a demonstração também a partir da seleção de perfil, com uma sessão já existente.
