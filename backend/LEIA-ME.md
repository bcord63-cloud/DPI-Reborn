# Servidor do DPI Reborn (Supabase), passo a passo pelo celular

O login, o papel de Owner e o catálogo publicado ficam num servidor. Quem decide se alguém é Owner é o servidor (regras RLS do banco), nunca o app. Mexer em SharedPreferences ou no APK não dá acesso de Owner.

## 1. Criar o projeto (grátis)
1. Entre em supabase.com e crie uma conta e um projeto (**New project**). Anote a senha do banco; você não vai precisar dela no app.
2. **Authentication → Sign In / Providers → Email**: desligue **Confirm email**. (As contas usam só usuário e senha, sem e-mail real, então não há como confirmar nem recuperar por e-mail.)

## 2. Criar as tabelas e regras
1. **SQL Editor → New query**.
2. Abra o `supabase_setup.sql` deste repositório, copie TUDO, cole e toque em **Run**. Deve aparecer "Success".

## 3. Criar o usuário Owner (a senha fica só com você)
1. **Authentication → Users → Add user → Create new user**.
2. E-mail: `evoldpireborn@users.dpireborn.app` (o app converte o usuário `evoldpireborn` neste e-mail).
3. Senha: escolha a sua. **Use uma senha NOVA**: a que foi escrita na conversa com a Claude ficou no histórico do chat e deve ser considerada exposta.
4. Marque **Auto Confirm User** e crie.
5. No **SQL Editor**, rode: `update public.profiles set role = 'owner' where username = 'evoldpireborn';`
6. Faça isso ANTES de distribuir o app: assim o nome `evoldpireborn` já está ocupado e ninguém consegue se cadastrar com ele.

## 4. Ligar o app ao servidor
1. **Project Settings → API**: copie a **Project URL** e a chave **anon / publishable** (a chave pública).
2. Mande essas duas para mim, ou edite `app/src/main/assets/backend.json`:
   `{"url": "https://SEU-PROJETO.supabase.co", "anonKey": "SUA-CHAVE-PUBLICA"}`
3. **Nunca** coloque a chave `service_role` em lugar nenhum (ela dá poder total). A chave anon é feita para ficar no app; quem protege os dados são as regras do banco.

## O que o servidor garante
- Senhas guardadas com hash pelo Supabase Auth (nunca em texto puro).
- `profiles.role` não pode ser alterado por nenhum cliente (não há política de escrita).
- Só o Owner cria, edita, publica e remove apps e capas. Qualquer pessoa lê só o que está publicado.
- O histórico de alterações é gravado por gatilhos e só o Owner lê.

## Limites
- O arquivo `.pkg` NÃO é hospedado aqui (o plano grátis limita arquivos pequenos). O Owner informa o link https do PKG (por exemplo, o arquivo numa Release do GitHub). Capas pequenas ficam no Storage.
- Sem e-mail real não existe "esqueci minha senha": quem perder a senha precisa que o Owner apague a conta no painel para recadastrar.
- Publique só conteúdo que você tem direito de distribuir.
