# Instruções do projeto

## Arquitetura Android obrigatória

O Nuvio-Smart-Plus será desenvolvido, compilado e distribuído exclusivamente para a ABI Android `armeabi-v7a` (ARMv7, 32 bits), conforme decisão do proprietário.

- A regra vale para todas as alterações futuras, variantes, builds, atualizações, APKs, AABs, bibliotecas nativas e dependências nativas do aplicativo.
- Configure a compilação Android para incluir somente `armeabi-v7a`. Não inclua `arm64-v8a`, `x86` ou `x86_64` nas entregas.
- Garanta que cada dependência com código nativo forneça `armeabi-v7a`. Ao gerar APK ou AAB, inspecione as bibliotecas nativas e falhe a validação se houver ABI diferente ou faltar uma biblioteca nativa exigida.
- Um APK sem bibliotecas nativas não terá diretórios `lib/<ABI>`; nesse caso, valide a configuração e as dependências sem exigir a presença de um arquivo `.so`.
- Execute os testes de dispositivo no ambiente ARMv7 quando disponível. Testes em outro ambiente podem complementar a validação apenas se possível, sem gerar ou distribuir variantes de aplicativo para outras ABIs; informe claramente o que não foi testado no ARMv7.
- Só altere essa regra mediante nova instrução explícita do proprietário.

## Fluxo obrigatório no GitHub

- Desenvolva cada atualização no repositório `maurotrindade77/Nuvio-Smart-Plus`, em uma branch para revisão, com as mudanças registradas em commits no GitHub.
- Compile o aplicativo e assine o APK de teste pelo GitHub Actions a partir do commit identificado. Verifique a assinatura do APK final e confirme que as bibliotecas nativas empacotadas usam exclusivamente `armeabi-v7a`.
- Mantenha a chave de assinatura do canal de teste protegida nos segredos do GitHub Actions. Preserve a identidade do pacote e a chave ao atualizar uma instalação existente. Se faltar a chave esperada ou uma verificação falhar, informe o bloqueio antes da publicação.
- Publique o APK de teste assinado como arquivo de uma pré-release no GitHub Releases. Associe a tag ao commit compilado e confira se o SHA-256 do arquivo publicado coincide com o do APK verificado no Actions.
- Na entrega de cada atualização para teste, informe a tag, o commit, o SHA-256 e o link direto do GitHub para baixar o APK assinado. Inclua o link da execução do GitHub Actions.
- Em cada prompt de atualização para o Codex, explicite tanto a ABI exclusiva `armeabi-v7a` (ARMv7, 32 bits) quanto o fluxo de desenvolvimento no GitHub, compilação e assinatura no Actions, publicação no Releases e entrega do link do APK.
