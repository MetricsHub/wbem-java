/*
  (C) Copyright IBM Corp. 2006, 2013

  THIS FILE IS PROVIDED UNDER THE TERMS OF THE ECLIPSE PUBLIC LICENSE
  ("AGREEMENT"). ANY USE, REPRODUCTION OR DISTRIBUTION OF THIS FILE
  CONSTITUTES RECIPIENTS ACCEPTANCE OF THE AGREEMENT.

  You can obtain a current copy of the Eclipse Public License from
  http://www.opensource.org/licenses/eclipse-1.0.php

  @author : Endre Bak, ebak@de.ibm.com
 * 
 * Flag       Date        Prog         Description
 * -------------------------------------------------------------------------------
 * 1565892    2006-12-04  ebak         Make SBLIM client JSR48 compliant
 * 1663270    2007-02-19  ebak         Minor performance problems
 * 1660756    2007-02-22  ebak         Embedded object support
 * 1720707    2007-05-17  ebak         Conventional Node factory for CIM-XML SAX parser
 * 2003590    2008-06-30  blaschke-oss Change licensing from CPL to EPL
 * 2524131    2009-01-21  raman_arora  Upgrade client to JDK 1.5 (Phase 1)
 * 2531371    2009-02-10  raman_arora  Upgrade client to JDK 1.5 (Phase 2)
 * 2797550    2009-06-01  raman_arora  JSR48 compliance - add Java Generics
 * 3598613    2013-01-11  blaschke-oss different data type in cim instance and cim object path
 */

package org.metricshub.wbem.sblim.cimclient.internal.cimxml.sax.node;

/*-
 * ╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲
 * WBEM Java Client
 * ჻჻჻჻჻჻
 * Copyright 2023 - 2025 MetricsHub
 * ჻჻჻჻჻჻
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 * ╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱
 */

import java.util.ArrayList;
import org.metricshub.wbem.javax.cim.CIMInstance;
import org.metricshub.wbem.javax.cim.CIMObjectPath;
import org.metricshub.wbem.javax.cim.CIMProperty;
import org.metricshub.wbem.sblim.cimclient.internal.cim.CIMHelper;
import org.metricshub.wbem.sblim.cimclient.internal.cimxml.LocalPathBuilder;
import org.metricshub.wbem.sblim.cimclient.internal.cimxml.sax.SAXSession;
import org.metricshub.wbem.sblim.cimclient.internal.util.WBEMConfiguration;
import org.xml.sax.Attributes;
import org.xml.sax.SAXException;

/**
 * <pre>
 * ELEMENT INSTANCE (QUALIFIER*, (PROPERTY | PROPERTY.ARRAY | PROPERTY.REFERENCE)*)
 * ATTLIST INSTANCE
 *   %ClassName;
 *   xml:lang   NMTOKEN      #IMPLIED
 * </pre>
 */
public class InstanceNode extends AbstractObjectNode {
	private String iClassName;

	/**
	 * FIXME: What to do with the qualifiers? JSR48 doesn't specify qualifiers
	 * for CIMInstance!
	 */
	private QualifiedNodeHandler iQualiHandler;

	private ArrayList<CIMProperty<?>> iCIMPropAL;

	/**
	 * Set by the parent ERROR node before init(), consumed by init().
	 */
	private boolean iErrorChild;

	/**
	 * true when this INSTANCE has no CLASSNAME, is a direct child of ERROR and
	 * may only wrap INSTANCE elements (seen on Hitachi VSP SMI-S providers).
	 */
	private boolean iWrapper;

	private ArrayList<CIMInstance> iWrappedInstAL;

	/**
	 * Ctor.
	 */
	public InstanceNode() {
		super(INSTANCE);
	}

	/**
	 * Called by the parent ERROR node before init(): an INSTANCE without
	 * CLASSNAME is then read as a wrapper of INSTANCE elements.
	 */
	void setErrorChild() {
		this.iErrorChild = true;
	}

	@Override
	public void init(Attributes pAttribs, SAXSession pSession) throws SAXException {
		boolean errorChild = this.iErrorChild;
		this.iErrorChild = false;
		this.iLocalPath = pSession.getDefLocalPath();
		this.iQualiHandler = new QualifiedNodeHandler();
		this.iCIMPropAL = null;
		this.iWrappedInstAL = null;
		this.iWrapper = errorChild && pAttribs.getValue("CLASSNAME") == null;
		this.iClassName = this.iWrapper ? null : getClassName(pAttribs);
	}

	/**
	 * @param pData
	 */
	@Override
	public void parseData(String pData) {
		// no data
	}

	private static final String[] ALLOWED_CHILDREN = { QUALIFIER, PROPERTY, PROPERTY_ARRAY, PROPERTY_REFERENCE };

	@Override
	public void testChild(String pNodeNameEnum) throws SAXException {
		if (this.iWrapper) {
			if (pNodeNameEnum == INSTANCE) return;
			throw new SAXException("CLASSNAME attribute not found!");
		}
		for (int i = 0; i < ALLOWED_CHILDREN.length; i++) if (ALLOWED_CHILDREN[i] == pNodeNameEnum) return;
		throw new SAXException(getNodeName() + " node cannot have " + pNodeNameEnum + " child node!");
	}

	@Override
	public void childParsed(Node pChild) {
		if (this.iWrapper) {
			if (this.iWrappedInstAL == null) this.iWrappedInstAL = new ArrayList<CIMInstance>();
			this.iWrappedInstAL.add(((InstanceNode) pChild).getCIMInstance());
			return;
		}
		if (this.iQualiHandler.addQualifierNode(pChild)) return;
		if (this.iCIMPropAL == null) this.iCIMPropAL = new ArrayList<CIMProperty<?>>();
		this.iCIMPropAL.add(((AbstractPropertyNode) pChild).getCIMProperty());
	}

	@Override
	public void testCompletness() throws SAXException {
		// all child nodes are optional, but a wrapper without CLASSNAME must wrap
		if (this.iWrapper && this.iWrappedInstAL == null) throw new SAXException("CLASSNAME attribute not found!");
	}

	/**
	 * isWrapper
	 *
	 * @return true if this INSTANCE has no CLASSNAME and only wraps INSTANCE
	 *         elements (allowed only as a direct child of ERROR)
	 */
	boolean isWrapper() {
		return this.iWrapper;
	}

	/**
	 * getWrappedCIMInstances
	 *
	 * @return the instances wrapped by this INSTANCE, see isWrapper()
	 */
	ArrayList<CIMInstance> getWrappedCIMInstances() {
		return this.iWrappedInstAL;
	}

	/**
	 * getCIMInstance
	 *
	 * @return CIMInstance
	 */
	public CIMInstance getCIMInstance() {
		return new CIMInstance(LocalPathBuilder.build(this.iLocalPath, this.iClassName, null), getProps());
	}

	/**
	 * getCIMInstance
	 *
	 * @param pObjPath
	 * @return CIMInstance with the provided object path
	 */
	public CIMInstance getCIMInstance(CIMObjectPath pObjPath) {
		if (
			WBEMConfiguration.getGlobalConfiguration().synchronizeNumericKeyDataTypes()
		) return CIMHelper.CIMInstanceWithSynchonizedNumericKeyDataTypes(pObjPath, getProps());
		return new CIMInstance(pObjPath, getProps());
	}

	/**
	 * @see ValueIf#getValue()
	 * @return CIMInstance
	 */
	public Object getValue() {
		return getCIMInstance();
	}

	private static final CIMProperty<?>[] EMPTY_PA = new CIMProperty[0];

	private CIMProperty<?>[] getProps() {
		if (this.iCIMPropAL == null) return null;
		return this.iCIMPropAL.toArray(EMPTY_PA);
	}
}
