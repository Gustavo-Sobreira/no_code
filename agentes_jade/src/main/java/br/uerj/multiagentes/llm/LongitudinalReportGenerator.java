package br.uerj.multiagentes.llm;

import org.bson.Document;

public interface LongitudinalReportGenerator {
    String generate(String prompt, Document input) throws Exception;
}
