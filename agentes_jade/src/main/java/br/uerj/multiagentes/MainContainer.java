package br.uerj.multiagentes;

import jade.core.Profile;
import jade.core.ProfileImpl;
import jade.core.Runtime;
import jade.wrapper.AgentContainer;

public class MainContainer {

    public static void main(String[] args) {
        try {
            Runtime rt = Runtime.instance();
            Profile profile = new ProfileImpl();

            AgentContainer container = rt.createMainContainer(profile);

            container.createNewAgent(
                    "coordinator_agent",
                    "br.uerj.multiagentes.agentes.CoordinatorAgent",
                    null).start();

            container.createNewAgent(
                    "git_agent",
                    "br.uerj.multiagentes.agentes.GitAgent",
                    null).start();

            container.createNewAgent(
                    "git_strategist_agent",
                    "br.uerj.multiagentes.agentes.GitStrategistAgent",
                    null).start();

            container.createNewAgent(
                    "code_analyzer_agent",
                    "br.uerj.multiagentes.agentes.CodeAnalyzerAgent",
                    null).start();

            container.createNewAgent(
                    "comparator_agent",
                    "br.uerj.multiagentes.agentes.ComparatorAgent",
                    null).start();

            container.createNewAgent(
                    "senior_risk_agent",
                    "br.uerj.multiagentes.agentes.SeniorRiskAgent",
                    null).start();

            container.createNewAgent(
                    "senior_code_agent",
                    "br.uerj.multiagentes.agentes.SeniorCodeAgent",
                    null).start();

            container.createNewAgent(
                    "llm_agent",
                    "br.uerj.multiagentes.agentes.LLMAgent",
                    null).start();

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
