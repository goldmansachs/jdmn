package com.gs.dmn.signavio;

import com.gs.dmn.AbstractTest;
import com.gs.dmn.Graph;
import com.gs.dmn.TypeReference;
import com.gs.dmn.ast.TDMNElement;
import com.gs.dmn.ast.TDRGElement;
import com.gs.dmn.ast.TDefinitions;
import com.gs.dmn.ast.TItemDefinition;
import com.gs.dmn.error.SemanticErrorException;
import com.gs.dmn.runtime.Pair;
import com.gs.dmn.serialization.DMNSerializer;
import com.gs.dmn.serialization.xstream.XMLDMNSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.net.URI;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SignavioDMNModelRepositoryTest extends AbstractTest {
    private SignavioDMNModelRepository dmnModelRepository;
    private final DMNSerializer dmnSerializer = new XMLDMNSerializer(LOGGER, this.inputParameters);

    @BeforeEach
    public void setUp() {
        String pathName = "dmn/complex/Example credit decision.dmn";
        this.dmnModelRepository = readModels(pathName);
    }

    @Test
    void testGetDiagramId() {
        assertNull(this.dmnModelRepository.getDiagramId((TDMNElement) null));
        TDRGElement decision = this.dmnModelRepository.findDRGElementByName("processPriorIssues");
        assertNotNull(decision);
        assertEquals("9acf44f2b05343d79fc35140c493c1e0", this.dmnModelRepository.getDiagramId(decision));
        assertEquals("9acf44f2b05343d79fc35140c493c1e0", this.dmnModelRepository.getDiagramId(this.dmnModelRepository.getAllDefinitions().get(0)));
    }

    @Test
    void testGetDiagramIdFromModel() {
        assertThrows(SemanticErrorException.class, () -> this.dmnModelRepository.getDiagramId(null));
    }

    @Test
    void testGetShapeId() {
        assertNull(this.dmnModelRepository.getShapeId(null));
        TDRGElement decision = this.dmnModelRepository.findDRGElementByName("processPriorIssues");
        assertNotNull(decision);
        assertEquals("sid-F7FAA264-FA92-4952-A302-2BEADD9DCC59", this.dmnModelRepository.getShapeId(decision));
    }

    @Test
    void testGetGlossaryId() {
        assertNull(this.dmnModelRepository.getGlossaryId(null));
        TDefinitions model = getDefinitions(this.dmnModelRepository);
        assertNotNull(model);
        TItemDefinition itemDefinition = this.dmnModelRepository.lookupItemDefinition(model, TypeReference.toTypeReference(model, "creditIssueType"));
        assertNotNull(itemDefinition);
        assertEquals("3aa8101e7bad40dd87d293f33b5ae045", this.dmnModelRepository.getGlossaryId(itemDefinition));
    }

    @Test
    void testDiagramIdGraph() {
        String modelPath = "dmn/complex/ParentLinked.dmn";
        this.dmnModelRepository = readModels(modelPath);
        TDefinitions model = getDefinitions(this.dmnModelRepository);
        assertNotNull(model);
        Graph<String> diagramIdGraph = this.dmnModelRepository.createDiagramIdGraph(model);
        List<String> expectedNodes = List.of(
                "c3d5f975281b4d2f829ee2c77b320f01",
                "80afa9e878bb4885a8f5be36b6f16abc"
        );
        assertEquals(expectedNodes, diagramIdGraph.getNodes());
        List<Pair<String, List<String>>> expectedEdges = List.of(
                new Pair<>("80afa9e878bb4885a8f5be36b6f16abc", List.of("c3d5f975281b4d2f829ee2c77b320f01"))
        );
        assertEquals(expectedEdges, diagramIdGraph.getEdges());
    }

    @Test
    void testGroupByDisplayName() {
        String modelPath = "dmn/complex/ParentLinked.dmn";
        this.dmnModelRepository = readModels(modelPath);
        TDefinitions model = getDefinitions(this.dmnModelRepository);
        assertNotNull(model);
        Map<String, List<TItemDefinition>> groupsByDisplayName = this.dmnModelRepository.groupElementsByDisplayName(model.getItemDefinition());
        List<String> expectedNames = List.of("abc", "num", "SomethingElse");
        assertEquals(expectedNames, groupsByDisplayName.keySet().stream().toList());
    }

    @Test
    void testPartition() {
        String modelPath = "dmn/complex/ParentLinked.dmn";
        this.dmnModelRepository = readModels(modelPath);
        TDefinitions model = getDefinitions(this.dmnModelRepository);
        assertNotNull(model);
        List<TItemDefinition> itemDefinitions = model.getItemDefinition();
        List<List<TItemDefinition>> partitions = this.dmnModelRepository.partition(itemDefinitions, (a, b) -> a.getTypeRef().equals(b.getTypeRef()));
        String expectedPartition = "[[TItemDefinition(abc), TItemDefinition(num), TItemDefinition(somethingElse)]]";
        assertEquals(expectedPartition, partitions.toString());
    }

    @Test
    void testFindDRGElementByLabel() {
        TDRGElement processPriorIssues = this.dmnModelRepository.findDRGElementByLabel("processPriorIssues", "9acf44f2b05343d79fc35140c493c1e0", "sid-F7FAA264-FA92-4952-A302-2BEADD9DCC59");
        assertNull(processPriorIssues);
        processPriorIssues = this.dmnModelRepository.findDRGElementByLabel("Process prior issues", "9acf44f2b05343d79fc35140c493c1e0", "sid-F7FAA264-FA92-4952-A302-2BEADD9DCC59");
        assertEquals("processPriorIssues", processPriorIssues.getName());
    }

    @Override
    protected URI resource(String path) {
        return signavioResource(path);
    }

    private SignavioDMNModelRepository readModels(String pathName) {
        File input = new File(resource(pathName));
        List<TDefinitions> definitionsList = this.dmnSerializer.readModels(input);
        return new SignavioDMNModelRepository(definitionsList, SignavioTestConstants.SIG_EXT_NAMESPACE);
    }
}