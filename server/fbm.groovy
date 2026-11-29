// FileBot Remote — script auxiliar (solo si FileBot Node no acepta `-script g:` inline).
// Copiar a la carpeta de scripts del contenedor (por defecto /data/scripts/fbm.groovy)
//   y configurar esa carpeta en la app: Ajustes › Avanzado.
// Ejecuta un fragmento Groovy que envía la app en base64: --def code=<base64>
// El fragmento imprime su resultado como JSON entre <<<JSON y JSON>>>.

def pick = { String k ->
    for (n in ['_def', '__defs']) {
        if (binding.hasVariable(n)) {
            def m = binding.getVariable(n)
            if (m instanceof Map && m[k]) return m[k].toString()
        }
    }
    return binding.hasVariable(k) ? binding.getVariable(k)?.toString() : null
}

def emitErr = { String msg ->
    println '<<<JSON'
    println groovy.json.JsonOutput.toJson([error: msg])
    println 'JSON>>>'
}

def c = pick('code')
if (!c) {
    emitErr('fbm.groovy: falta --def code=<base64>')
    return
}

try {
    def src = new String(c.decodeBase64(), 'UTF-8')
    new GroovyShell(this.class.classLoader, new Binding()).evaluate(src)
} catch (Throwable e) {
    emitErr('fbm.groovy: ' + e.toString())
}
