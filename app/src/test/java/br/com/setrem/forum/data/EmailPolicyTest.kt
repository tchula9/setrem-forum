package br.com.setrem.forum.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmailPolicyTest {
    private val domain = "setrem.com.br"

    private fun allowed(email: String) = EmailPolicy.isAllowed(email, domain)

    @Test
    fun aceitaDominioExatoESubdominios() {
        assertTrue(allowed("joao.silva@setrem.com.br"))
        assertTrue(allowed("maria@aluno.setrem.com.br"))
        assertTrue(allowed("x@a.b.setrem.com.br"))
        assertTrue(allowed("ana+forum@setrem.com.br"))
    }

    @Test
    fun normalizaEspacosEMaiusculas() {
        assertTrue(allowed("  Joao.Silva@SETREM.com.BR  "))
        assertEquals("joao@setrem.com.br", EmailPolicy.normalize("  JOAO@Setrem.com.br "))
    }

    @Test
    fun rejeitaTruquesDeDominio() {
        assertFalse(allowed("x@evilsetrem.com.br"))
        assertFalse(allowed("x@setrem.com.br.evil.com"))
        assertFalse(allowed("x@setrem.com"))
        assertFalse(allowed("x@gmail.com"))
        assertFalse(allowed("x@.setrem.com.br"))
        assertFalse(allowed("x@a..setrem.com.br"))
        assertFalse(allowed("x@-a.setrem.com.br"))
        assertFalse(allowed("x@setrem.com.br."))
    }

    @Test
    fun rejeitaFormatosInvalidos() {
        assertFalse(allowed("x@y@setrem.com.br"))
        assertFalse(allowed("@setrem.com.br"))
        assertFalse(allowed("setrem.com.br"))
        assertFalse(allowed(""))
        assertFalse(allowed("jo ao@setrem.com.br"))
        assertFalse(allowed(".joao@setrem.com.br"))
        assertFalse(allowed("joao.@setrem.com.br"))
        assertFalse(allowed("jo..ao@setrem.com.br"))
        assertFalse(allowed("joão@setrem.com.br"))
        assertFalse(allowed("x@setrem.com.br\nx@gmail.com"))
    }

    @Test
    fun dominioConfiguradoAceitaArrobaEMaiusculas() {
        assertTrue(EmailPolicy.isAllowed("a@setrem.com.br", "@SETREM.com.br"))
        assertFalse(EmailPolicy.isAllowed("a@setrem.com.br", ""))
    }

    @Test
    fun handleIgualAoCalculadoPelasRegras() {
        // Regras: email.lower().split('@')[0].replace('[^a-z0-9._]', '')
        assertEquals("joao.silva", EmailPolicy.handleFrom("Joao.Silva@setrem.com.br"))
        assertEquals("anaforum", EmailPolicy.handleFrom("ana+forum@setrem.com.br"))
        assertEquals("maria_souza", EmailPolicy.handleFrom("maria_souza@aluno.setrem.com.br"))
        assertEquals("a.b", EmailPolicy.handleFrom("a-.b@setrem.com.br"))
        assertEquals("ab", EmailPolicy.handleFrom("a'b@setrem.com.br"))
        // Sem cortes nem ajustes: 64 caracteres continuam 64.
        val longo = "a".repeat(30) + "." + "b".repeat(33)
        assertEquals(longo, EmailPolicy.handleFrom("$longo@setrem.com.br"))
        assertEquals(64, EmailPolicy.handleFrom("$longo@setrem.com.br").length)
    }

    @Test
    fun recusaEmailSemHandlePossivel() {
        assertEquals("", EmailPolicy.handleFrom("+++@setrem.com.br"))
        assertFalse(allowed("+++@setrem.com.br"))
        assertFalse(allowed("-@setrem.com.br"))
        assertFalse(allowed("a".repeat(65) + "@setrem.com.br"))
        assertTrue(allowed("a".repeat(64) + "@setrem.com.br"))
    }
}
