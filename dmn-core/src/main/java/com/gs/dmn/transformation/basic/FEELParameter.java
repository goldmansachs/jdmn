package com.gs.dmn.transformation.basic;

import com.gs.dmn.DRGElementReference;
import com.gs.dmn.ast.TInformationItem;
import com.gs.dmn.el.analysis.semantics.type.Parameter;
import com.gs.dmn.el.analysis.semantics.type.Type;

public class FEELParameter implements Parameter {
    // InformationItem or DRGElementReference
    private final Object modelElement;
    private final String name;
    private Type type;

    public FEELParameter(Object modelElement, String name, Type type) {
        this.modelElement = modelElement;
        this.name = name;
        this.type = type;
    }

    public FEELParameter(Object modelElement, Type type) {
        this.modelElement = modelElement;
        if (modelElement instanceof DRGElementReference) {
            this.name = ((DRGElementReference<?>) modelElement).getElementName();
        } else if (modelElement instanceof TInformationItem) {
            this.name = ((TInformationItem) modelElement).getName();
        } else {
            throw new IllegalArgumentException(String.format("Illegal model element '%s'", modelElement.getClass().getSimpleName()));
        }
        this.type = type;
    }

    public Object getModelElement() {
        return modelElement;
    }

    @Override
    public String getName() {
        return this.name;
    }

    @Override
    public Type getType() {
        return type;
    }

    @Override
    public void setType(Type type) {
        this.type = type;
    }

    @Override
    public boolean isOptional() {
        return false;
    }

    @Override
    public boolean isVarArg() {
        return false;
    }

    @Override
    public String toString() {
        return String.format("%s(%s, %s)", this.getClass().getSimpleName(), name, type);
    }
}
