package org.metricshub.wbem.sblim.cimclient.internal.wbem;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.metricshub.wbem.javax.cim.CIMInstance;
import org.metricshub.wbem.javax.cim.CIMObjectPath;
import org.metricshub.wbem.javax.cim.UnsignedInteger32;
import org.metricshub.wbem.javax.wbem.WBEMException;
import org.xml.sax.SAXException;

/**
 * An ERROR whose CIM_Error instance is wrapped in an INSTANCE without
 * CLASSNAME (Hitachi VSP SMI-S provider), parsed by the SAX and PULL parsers
 * used for HTTP answers.
 */
class ErrorWrappedInstanceTest {
	private static final String CLASSNAME_NOT_FOUND = "CLASSNAME attribute not found!";

	/**
	 * Answer captured from a Hitachi VSP G200 SMI-S provider (HTTP 200).
	 */
	private static final String VSP_ACCESS_DENIED =
		"<?xml version=\"1.0\" ?><CIM CIMVERSION=\"2.8\" DTDVERSION=\"2.4\"><MESSAGE ID=\"797718\" PROTOCOLVERSION=\"1.4\">" +
		"<SIMPLERSP><IMETHODRESPONSE NAME=\"EnumerateInstances\"><ERROR CODE=\"2\" DESCRIPTION=\"Access denied.\">" +
		"<INSTANCE><INSTANCE CLASSNAME=\"CIM_Error\">" +
		"<PROPERTY NAME=\"ErrorType\" TYPE=\"uint16\"><VALUE>4</VALUE></PROPERTY>" +
		"<PROPERTY NAME=\"OtherErrorType\" TYPE=\"string\"></PROPERTY>" +
		"<PROPERTY NAME=\"OwningEntity\" TYPE=\"string\"><VALUE>DMTF</VALUE></PROPERTY>" +
		"<PROPERTY NAME=\"MessageID\" TYPE=\"string\"><VALUE>WIPG0201</VALUE></PROPERTY>" +
		"<PROPERTY NAME=\"Message\" TYPE=\"string\"><VALUE>Access denied.</VALUE></PROPERTY>" +
		"<PROPERTY.ARRAY NAME=\"MessageArguments\" TYPE=\"string\"></PROPERTY.ARRAY>" +
		"<PROPERTY NAME=\"PerceivedSeverity\" TYPE=\"uint16\"><VALUE>0</VALUE></PROPERTY>" +
		"<PROPERTY NAME=\"ProbableCause\" TYPE=\"uint16\"><VALUE>0</VALUE></PROPERTY>" +
		"<PROPERTY NAME=\"ProbableCauseDescription\" TYPE=\"string\"></PROPERTY>" +
		"<PROPERTY.ARRAY NAME=\"RecommendedActions\" TYPE=\"string\"></PROPERTY.ARRAY>" +
		"<PROPERTY NAME=\"ErrorSource\" TYPE=\"string\"></PROPERTY>" +
		"<PROPERTY NAME=\"ErrorSourceFormat\" TYPE=\"uint16\"><VALUE>0</VALUE></PROPERTY>" +
		"<PROPERTY NAME=\"OtherErrorSourceFormat\" TYPE=\"string\"></PROPERTY>" +
		"<PROPERTY NAME=\"CIMStatusCode\" TYPE=\"uint32\"><VALUE>2</VALUE></PROPERTY>" +
		"<PROPERTY NAME=\"CIMStatusCodeDescription\" TYPE=\"string\"><VALUE>CIM_ERR_ACCESS_DENIED</VALUE></PROPERTY>" +
		"</INSTANCE></INSTANCE></ERROR></IMETHODRESPONSE></SIMPLERSP></MESSAGE></CIM>";

	private static final String RESPONSE_START =
		"<?xml version=\"1.0\" ?><CIM CIMVERSION=\"2.0\" DTDVERSION=\"2.0\"><MESSAGE ID=\"1\" PROTOCOLVERSION=\"1.0\">" +
		"<SIMPLERSP><IMETHODRESPONSE NAME=\"EnumerateInstances\">";

	private static final String RESPONSE_END = "</IMETHODRESPONSE></SIMPLERSP></MESSAGE></CIM>";

	private static final String CIM_ERROR_INSTANCE =
		"<INSTANCE CLASSNAME=\"CIM_Error\"><PROPERTY NAME=\"CIMStatusCode\" TYPE=\"uint32\"><VALUE>2</VALUE></PROPERTY></INSTANCE>";

	private static final String CLASSLESS_INSTANCE =
		"<INSTANCE><PROPERTY NAME=\"Name\" TYPE=\"string\"><VALUE>root</VALUE></PROPERTY></INSTANCE>";

	private static InputStreamReader reader(String pXml) {
		return new InputStreamReader(
			new ByteArrayInputStream(pXml.getBytes(StandardCharsets.UTF_8)),
			StandardCharsets.UTF_8
		);
	}

	private static CIMObjectPath path() {
		return new CIMObjectPath("https", "vsp", "5989", "root/Interop", null, null);
	}

	/**
	 * Parses the answer with the SAX parser, as WBEMClientCIMXML.getIterator()
	 * does.
	 */
	private static WBEMException saxError(String pXml) throws Exception {
		CloseableIteratorSAX iterator = new CloseableIteratorSAX(reader(pXml), path());
		RuntimeException e = assertThrows(RuntimeException.class, iterator::hasNext);
		return assertInstanceOf(WBEMException.class, e.getCause());
	}

	/**
	 * Parses the answer with the PULL parser, as WBEMClientCIMXML.getIterator()
	 * does.
	 */
	private static Throwable pullFailure(String pXml) {
		CloseableIteratorPULL iterator = new CloseableIteratorPULL(reader(pXml), path());
		RuntimeException e = assertThrows(RuntimeException.class, iterator::hasNext);
		assertNotNull(e.getCause());
		return e.getCause();
	}

	private static void assertAccessDenied(WBEMException pException) {
		assertEquals(WBEMException.CIM_ERR_ACCESS_DENIED, pException.getID());
		assertEquals("Access denied.", pException.getMessage());
		CIMInstance[] errors = pException.getCIMErrors();
		assertNotNull(errors);
		assertEquals(1, errors.length);
		assertEquals("CIM_Error", errors[0].getClassName());
		assertEquals(new UnsignedInteger32(2), errors[0].getPropertyValue("CIMStatusCode"));
		assertEquals("CIM_ERR_ACCESS_DENIED", errors[0].getPropertyValue("CIMStatusCodeDescription"));
		assertEquals("WIPG0201", errors[0].getPropertyValue("MessageID"));
	}

	private static void assertSaxClassNameNotFound(String pXml) {
		SAXException e = assertThrows(SAXException.class, () -> new CloseableIteratorSAX(reader(pXml), path()));
		assertEquals(CLASSNAME_NOT_FOUND, e.getMessage());
	}

	private static void assertPullClassNameNotFound(String pXml) {
		Throwable cause = pullFailure(pXml);
		assertInstanceOf(SAXException.class, cause);
		assertEquals(CLASSNAME_NOT_FOUND, cause.getMessage());
	}

	@Test
	void testVspAccessDeniedSax() throws Exception {
		assertAccessDenied(saxError(VSP_ACCESS_DENIED));
	}

	@Test
	void testVspAccessDeniedPull() {
		assertAccessDenied(assertInstanceOf(WBEMException.class, pullFailure(VSP_ACCESS_DENIED)));
	}

	@Test
	void testErrorWithPlainInstanceStillReadSax() throws Exception {
		WBEMException e = saxError(
			RESPONSE_START +
			"<ERROR CODE=\"2\" DESCRIPTION=\"Access denied.\">" +
			CIM_ERROR_INSTANCE +
			"</ERROR>" +
			RESPONSE_END
		);
		assertEquals(WBEMException.CIM_ERR_ACCESS_DENIED, e.getID());
		assertEquals(1, e.getCIMErrors().length);
		assertEquals("CIM_Error", e.getCIMErrors()[0].getClassName());
	}

	@Test
	void testClasslessInstanceOutsideErrorFails() {
		String wrapper =
			RESPONSE_START + "<IRETURNVALUE><INSTANCE>" + CIM_ERROR_INSTANCE + "</INSTANCE></IRETURNVALUE>" + RESPONSE_END;
		assertSaxClassNameNotFound(wrapper);
		assertPullClassNameNotFound(wrapper);

		String plain = RESPONSE_START + "<IRETURNVALUE>" + CLASSLESS_INSTANCE + "</IRETURNVALUE>" + RESPONSE_END;
		assertSaxClassNameNotFound(plain);
		assertPullClassNameNotFound(plain);
	}

	@Test
	void testPooledWrapperNodeIsNotAWrapperOutsideError() {
		// The INSTANCE node of the ERROR wrapper goes back to the node pool and is reused for the INSTANCE of the
		// second answer: it must not stay a wrapper there
		String multi =
			"<?xml version=\"1.0\" ?><CIM CIMVERSION=\"2.0\" DTDVERSION=\"2.0\"><MESSAGE ID=\"1\" PROTOCOLVERSION=\"1.0\">" +
			"<MULTIRSP>" +
			"<SIMPLERSP><IMETHODRESPONSE NAME=\"EnumerateInstances\"><ERROR CODE=\"2\"><INSTANCE>" +
			CIM_ERROR_INSTANCE +
			"</INSTANCE></ERROR></IMETHODRESPONSE></SIMPLERSP>" +
			"<SIMPLERSP><IMETHODRESPONSE NAME=\"EnumerateInstances\"><IRETURNVALUE><INSTANCE>" +
			CIM_ERROR_INSTANCE +
			"</INSTANCE></IRETURNVALUE></IMETHODRESPONSE></SIMPLERSP>" +
			"</MULTIRSP></MESSAGE></CIM>";
		// SAX only: the PULL parser reads a single SIMPLERSP
		assertSaxClassNameNotFound(multi);
	}

	@Test
	void testClasslessInstanceInsideErrorFailsUnlessWrapper() {
		// an INSTANCE without CLASSNAME holding properties
		String withProperties = RESPONSE_START + "<ERROR CODE=\"2\">" + CLASSLESS_INSTANCE + "</ERROR>" + RESPONSE_END;
		assertSaxClassNameNotFound(withProperties);
		assertPullClassNameNotFound(withProperties);

		// an empty INSTANCE without CLASSNAME
		String empty = RESPONSE_START + "<ERROR CODE=\"2\"><INSTANCE/></ERROR>" + RESPONSE_END;
		assertSaxClassNameNotFound(empty);
		assertPullClassNameNotFound(empty);

		// the wrapped INSTANCE without CLASSNAME, not a direct child of ERROR
		String nested =
			RESPONSE_START + "<ERROR CODE=\"2\"><INSTANCE>" + CLASSLESS_INSTANCE + "</INSTANCE></ERROR>" + RESPONSE_END;
		assertSaxClassNameNotFound(nested);
		assertPullClassNameNotFound(nested);

		// an INSTANCE with CLASSNAME cannot wrap INSTANCE elements
		String classWrapper =
			RESPONSE_START +
			"<ERROR CODE=\"2\"><INSTANCE CLASSNAME=\"CIM_Error\">" +
			CIM_ERROR_INSTANCE +
			"</INSTANCE></ERROR>" +
			RESPONSE_END;
		SAXException e = assertThrows(SAXException.class, () -> new CloseableIteratorSAX(reader(classWrapper), path()));
		assertEquals("INSTANCE node cannot have INSTANCE child node!", e.getMessage());
	}

	@Test
	void testWrapperOfSeveralInstances() throws Exception {
		String xml =
			RESPONSE_START +
			"<ERROR CODE=\"2\" DESCRIPTION=\"Access denied.\"><INSTANCE>" +
			CIM_ERROR_INSTANCE +
			CIM_ERROR_INSTANCE +
			"</INSTANCE></ERROR>" +
			RESPONSE_END;
		assertTwoCimErrors(saxError(xml));
		assertTwoCimErrors(assertInstanceOf(WBEMException.class, pullFailure(xml)));
	}

	private static void assertTwoCimErrors(WBEMException pException) {
		assertEquals(WBEMException.CIM_ERR_ACCESS_DENIED, pException.getID());
		assertEquals(2, pException.getCIMErrors().length);
		assertEquals("CIM_Error", pException.getCIMErrors()[0].getClassName());
		assertEquals("CIM_Error", pException.getCIMErrors()[1].getClassName());
	}
}
