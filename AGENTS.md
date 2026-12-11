# Instruções do projeto

## Arquitetura Android obrigatória

O Nuvio-Smart-Plus será desenvolvido, compilado e distribuído exclusivamente para a ABI Android `armeabi-v7a` (ARMv7, 32 bits), conforme decisão do proprietário.

- A regra vale para todas as alterações futuras, variantes, builds, atualizações, APKs, AABs, bibliotecas nativas e dependências nativas do aplicativo.
- Configure a compilação Android para incluir somente `armeabi-v7a`. Não inclua `arm64-v8a`, `x86` ou `x86_64` nas entregas.
- Garanta que cada dependência com código nativo forneça `armeabi-v7a`. Ao gerar APK ou AAB, inspecione as bibliotecas nativas e falhe a validação se houver ABI diferente ou faltar uma biblioteca nativa exigida.
- Um APK sem bibliotecas nativas não terá diretórios `lib/<ABI>`; nesse caso, valide a configuração e as dependências sem exigir a presença de um arquivo `.so`.
- Execute os testes de dispositivo no ambiente ARMv7 quando disponível. Testes em outro ambiente podem complementar a validação apenas se possível, sem gerar ou distribuir variantes de aplicativo para outras ABIs; informe claramente o que não foi testado no ARMv7.
- Só altere essa regra mediante nova instrução explícita do proprietário.
