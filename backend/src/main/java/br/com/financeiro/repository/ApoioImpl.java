package br.com.financeiro.repository;

import tools.jackson.databind.ObjectMapper;

/**
 *
 * @author josé henrique
 */
class ApoioImpl implements Apoio {
    private final Cifra cifra;
    private final ObjectMapper json;

    ApoioImpl(Cifra cifra, ObjectMapper json) {
        this.cifra = cifra;
        this.json = json;
    }

    @Override
    public Cifra cifra() {
        return cifra;
    }

    @Override
    public ObjectMapper json() {
        return json;
    }
}
