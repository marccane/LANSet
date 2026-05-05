package LANSet;

import java.util.List;
import java.util.Vector;

import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.tree.ErrorNode;
import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.RuleNode;
import org.antlr.v4.runtime.tree.TerminalNode;

import LANSet.Bytecode.Bytecode;

import static LANSet.Constants.*;
import static LANSet.LANSetLexer.*;

public class LANSetBaseVisitorImpl extends LANSetBaseVisitor<ReturnStruct>{

    @Override
    public ReturnStruct visitStart(LANSetParser.StartContext ctx) {
        String programID = ctx.prog_id.getText();
        System.out.println("Hola, " +  programID);

        program = new Bytecode(programID);
        bytecodeWriter = new BytecodeWriter(program);
        lineBreak = program.addConstant(BYTECODE_STRINGTYPE, "\n");

        ReturnStruct rs = visitChildren(ctx); //are we processing more than we should in here? should all the code from the start rule be added to the same vector?

        System.out.println("----------------");
        errorSemantic = errorSemantic || bytecodeWriter.errorSemantic;
        if (!errorSemantic)
        {
            rs.code.add(program.RETURN);

            Vector<Long> mainCode = new Vector<>();
            mainCode.add(program.INVOKESTATIC);
            bytecodeWriter.addLong(mainCode,program.mInitStatic);
            mainCode.addAll(rs.code);

            program.addMainCode(mainStackSize,nVar,mainCode);
            program.write();
            System.out.println("Generated " + programID + ".class");
        }
        else System.err.println(programID + ".class NOT generated");

        if(programID.endsWith("_d")) {
            program.show();
            System.out.println("VisitCount = " + visitCount);
        }

        return rs;
    }

    @Override
    public ReturnStruct visitType_declaration(LANSetParser.Type_declarationContext ctx) {
        ReturnStruct rs = new ReturnStruct();

        if(ctx.btype != null) {
            if (!identifierInUse(ctx.id.getText())) {
                registerAlias(ctx.id, ctx.btype);
            }
            else {
                errorSemantic = true;
                Companion.repeatedIdentifierError(ctx.id.getText(), ctx.id.getLine());
            }
        }
        else if(ctx.vector_definition() != null){
            if (!identifierInUse(ctx.id.getText())) {
                C_TYPE bType = Companion.processBaseType(C_TYPE.fromString(ctx.vector_definition().baseType.getText()));
                Registre r = new Registre(ctx.id.getText(), C_SUPERTYPE.VECTOR_SUPERTYPE, bType, ctx.id.getLine(),
                        ctx.id.getCharPositionInLine());
                r.setVecSize(Integer.parseInt(ctx.vector_definition().size.getText()));
                if (ctx.vector_definition().KW_START() != null) {
                    List<TerminalNode> ints = ctx.vector_definition().TK_INTEGER();
                    if (ints.size() >= 2)
                        r.setVecStart(Integer.parseInt(ints.get(1).getText()));
                }
                TS.inserir(ctx.id.getText(), r);
            }
            else {
                errorSemantic = true;
                Companion.repeatedIdentifierError(ctx.id.getText(), ctx.id.getLine());
            }
        }
        else if(ctx.tuple_definition() != null){
            if (!identifierInUse(ctx.id.getText())) {
                Registre r = new Registre(ctx.id.getText(), C_SUPERTYPE.TUPLE_SUPERTYPE,
                        C_TYPE.INVALID_TYPE, ctx.id.getLine(), ctx.id.getCharPositionInLine());
                LANSetParser.Tuple_definitionContext tupDef = ctx.tuple_definition();
                List<TerminalNode> types = tupDef.TK_BASETYPE();
                List<TerminalNode> names = tupDef.TK_IDENTIFIER();
                for (int i = 0; i < types.size(); i++) {
                    C_TYPE fieldType = Companion.processBaseType(
                            C_TYPE.fromString(types.get(i).getText()));
                    if (fieldType == C_TYPE.INVALID_TYPE) {
                        errorSemantic = true;
                        System.err.println("Semantic error: invalid field type in tuple "
                                + ctx.id.getText());
                        break;
                    }
                    Registre fieldReg = new Registre(names.get(i).getText(),
                            C_SUPERTYPE.VARIABLE_SUPERTYPE, fieldType,
                            names.get(i).getSymbol().getLine(), 0);
                    r.addField(fieldReg);
                }
                TS.inserir(ctx.id.getText(), r);
            } else {
                errorSemantic = true;
                Companion.repeatedIdentifierError(ctx.id.getText(), ctx.id.getLine());
            }
        }
        else {
            errorSemantic = true;
            System.err.println("Type declaration error");
        }

        return rs;
    }

    @Override
    public ReturnStruct visitTuple_definition(LANSetParser.Tuple_definitionContext ctx) {
        return visitChildren(ctx);
    }

    @Override
    public ReturnStruct visitAction_declaration(LANSetParser.Action_declarationContext ctx) {
        String name = ctx.TK_IDENTIFIER().getText();
        int line = ctx.TK_IDENTIFIER().getSymbol().getLine();

        if (identifierInUse(name)) {
            errorSemantic = true;
            Companion.repeatedIdentifierError(name, line);
            return new ReturnStruct();
        }

        Registre actionReg = new Registre(name, C_SUPERTYPE.ACTION_SUPERTYPE,
                C_TYPE.INVALID_TYPE, line, 0);

        List<ParamInfo> params = parseParams(ctx.formal_parameters());
        for (ParamInfo p : params) {
            Registre pr = new Registre(p.name, C_SUPERTYPE.VARIABLE_SUPERTYPE, p.type, p.line, 0);
            pr.setEntsor(p.entsor);
            if (p.typeReg != null) pr.setParent(p.typeReg);
            actionReg.addParam(pr);
        }

        String descriptor = buildDescriptor(params, C_TYPE.INVALID_TYPE);
        Long methodRef = program.addFunctionDef(name, descriptor);
        actionReg.setIndex(methodRef);

        TS.inserir(name, actionReg);
        return new ReturnStruct();
    }

    @Override
    public ReturnStruct visitFunction_declaration(LANSetParser.Function_declarationContext ctx) {
        String name = ctx.TK_IDENTIFIER().getText();
        int line = ctx.TK_IDENTIFIER().getSymbol().getLine();
        C_TYPE returnType = C_TYPE.fromString(ctx.TK_BASETYPE().getText());

        if (identifierInUse(name)) {
            errorSemantic = true;
            Companion.repeatedIdentifierError(name, line);
            return new ReturnStruct();
        }

        Registre funcReg = new Registre(name, C_SUPERTYPE.FUNCTION_SUPERTYPE,
                returnType, line, 0);

        List<ParamInfo> params = parseParams(ctx.formal_parameters());
        for (ParamInfo p : params) {
            Registre pr = new Registre(p.name, C_SUPERTYPE.VARIABLE_SUPERTYPE, p.type, p.line, 0);
            pr.setEntsor(p.entsor);
            if (p.typeReg != null) pr.setParent(p.typeReg);
            funcReg.addParam(pr);
        }

        String descriptor = buildDescriptor(params, returnType);
        Long methodRef = program.addFunctionDef(name, descriptor);
        funcReg.setIndex(methodRef);

        TS.inserir(name, funcReg);
        return new ReturnStruct();
    }

    @Override
    public ReturnStruct visitFormal_parameters(LANSetParser.Formal_parametersContext ctx) {
        return visitChildren(ctx);
    }

    @Override
    public ReturnStruct visitType(LANSetParser.TypeContext ctx) {
        ctx.tkType = ctx.typ.getType();
        ctx.line = ctx.typ.getLine();
        return visitChildren(ctx);
    }

    @Override
    public ReturnStruct visitConst_declaration(LANSetParser.Const_declarationContext ctx) {
        visit(ctx.value); //Visiting the const creates the code to push it to the stack but we discard it here

        if(identifierInUse(ctx.id.getText())){
            Companion.repeatedIdentifierError(ctx.id.getText(), ctx.id.getLine());
            errorSemantic=true;
        }
        else{
            C_TYPE valueType = ctx.value.typ;
            if (ctx.basetype.getText().equals(valueType.toString())){ //TODO simplify this
                Registre r = registerConstant(ctx.id,ctx.basetype);
                //Extract the character between the quotes
                String strValue = ctx.value.typ == C_TYPE.CHAR_TYPE ? ctx.value.text.substring(1,2) : ctx.value.text;
                Long dir = program.addConstName(r.getText(), Companion.bytecodeType(r.getType()), strValue); //TODO reuse constants
                r.setIndex(dir);
            }
            else if (valueType == C_TYPE.INT_TYPE && ctx.basetype.getText().equals(C_TYPE.FLOAT_TYPE.toString())){
                Registre r = registerConstant(ctx.id,ctx.basetype);
                Long dir = program.addConstName(r.getText(), Companion.bytecodeType(r.getType()), ctx.value.text); //TODO reuse constants
                r.setIndex(dir);
            }
            else{
                Companion.typeMismatchError2(ctx.id.getText(), ctx.id.getLine(), valueType.toString(),
                        C_TYPE.fromString(ctx.basetype.getText()));
                errorSemantic=true;
            }
        }
        return new ReturnStruct();
    }

    @Override
    public ReturnStruct visitBasetype_value(LANSetParser.Basetype_valueContext ctx) {
        Long value = -1L;
        ReturnStruct rs = new ReturnStruct();
        ctx.text = ctx.tk.getText();
        ctx.typ = Companion.cTypeFromTokenID(ctx.tk.getType());
        ctx.line = ctx.tk.getLine();

        switch(ctx.tk.getType()){ //TODO are we adding unnecessary constants when visiting constant_declaration?
            case TK_INTEGER:
                value = program.addConstant(BYTECODE_INTTYPE, ctx.tk.getText());
                break;
            case TK_BOOLEAN:
                value = program.addConstant(BYTECODE_BOOLTYPE, ctx.tk.getText().equals(BOOL_TRUE)?"Cert":"Fals");
                break;
            case TK_CHARACTER:
                value = program.addConstant(BYTECODE_CHARTYPE, ctx.tk.getText().substring(1,2));
                break;
            case TK_REAL:
                value = program.addConstant(BYTECODE_FLOATTYPE, ctx.tk.getText());
                break;
            default:
                errorSemantic = true;
                System.err.println("Basetype_value default case. This should not happen");
                break;
        }

        rs.code.add(program.LDC_W);
        rs.code.add(program.nByte(value,2));
        rs.code.add(program.nByte(value,1));
        return rs;
    }

    @Override
    public ReturnStruct visitVar_declaration(LANSetParser.Var_declarationContext ctx) {
        ReturnStruct rs = visitChildren(ctx);

        if(identifierInUseLocal(ctx.id.getText())){
            errorSemantic = true;
            Companion.repeatedIdentifierError(ctx.id.getText(), ctx.id.getLine());
        }
        else if(ctx.type().tkType == TK_IDENTIFIER) { //alias, tuple or vector
            Registre typeReg = TS.obtenir(ctx.type().getText());
            if(typeReg == null){
                errorSemantic = true;
                Companion.undefinedTypeError(ctx.type().getText(), ctx.type().line);
            }
            else if(typeReg.getSupertype() == C_SUPERTYPE.ALIAS_SUPERTYPE){
                Registre v = new Registre(ctx.id.getText(), C_SUPERTYPE.VARIABLE_SUPERTYPE,
                        typeReg.getType(), ctx.id.getLine(), ctx.id.getCharPositionInLine());
                long slot = nVar++;
                v.setIndex(slot);
                TS.inserir(ctx.id.getText(), v);
                emitZeroInit(rs.code, v.getType(), slot);
            }
            else if(typeReg.getSupertype() == C_SUPERTYPE.VECTOR_SUPERTYPE){
                Registre vecVariable = new Registre(ctx.id.getText(), C_SUPERTYPE.VARIABLE_SUPERTYPE,
                        typeReg.getType(), ctx.id.getLine(), ctx.id.getCharPositionInLine());
                vecVariable.setParent(typeReg);
                vecVariable.setIndex(nVar++);
                TS.inserir(ctx.id.getText(), vecVariable);

                bytecodeWriter.initVector(rs.code, typeReg.getType(), typeReg.getVecSize());
                rs.code.add(program.ASTORE);
                rs.code.add(vecVariable.getIndex());
            }
            else if(typeReg.getSupertype() == C_SUPERTYPE.TUPLE_SUPERTYPE){
                List<Registre> fields = typeReg.getFields();
                if (fields == null || fields.isEmpty()) {
                    errorSemantic = true;
                    System.err.println("Semantic error at line " + ctx.id.getLine()
                            + ": tuple type " + ctx.type().getText() + " has no fields.");
                } else {
                    Registre tupleVar = new Registre(ctx.id.getText(),
                            C_SUPERTYPE.VARIABLE_SUPERTYPE, C_TYPE.INVALID_TYPE,
                            ctx.id.getLine(), ctx.id.getCharPositionInLine());
                    tupleVar.setParent(typeReg);
                    tupleVar.setIndex(nVar);
                    for (Registre f : fields)
                        emitZeroInit(rs.code, f.getType(), nVar++);
                    TS.inserir(ctx.id.getText(), tupleVar);
                }
            }
            else{
                errorSemantic = true;
                System.err.println("Invalid supertype");
            }
        }
        else {
            registerBasetypeVariable(C_TYPE.fromString(ctx.type().getText()), ctx.id);
            long slot = nVar++;
            TS.obtenir(ctx.id.getText()).setIndex(slot);
            emitZeroInit(rs.code, C_TYPE.fromString(ctx.type().getText()), slot);
        }
        return rs;
    }

    @Override
    public ReturnStruct visitAction_definition(LANSetParser.Action_definitionContext ctx) {
        String name = ctx.TK_IDENTIFIER().getText();
        int line = ctx.TK_IDENTIFIER().getSymbol().getLine();

        Registre actionReg = TS.obtenir(name);
        if (actionReg == null || actionReg.getSupertype() != C_SUPERTYPE.ACTION_SUPERTYPE) {
            errorSemantic = true;
            System.err.println("Semantic error at line " + line
                    + ": action '" + name + "' is defined but not declared.");
            return new ReturnStruct();
        }

        SymTable<Registre> savedTS = TS;
        Long savedNVar = nVar;
        TS = new SymTable<>(savedTS);
        nVar = 0L;

        List<Registre> params = actionReg.getParams();
        if (params != null) {
            for (Registre p : params) {
                Registre localParam = new Registre(p.getText(), C_SUPERTYPE.VARIABLE_SUPERTYPE,
                        p.getType(), p.getLine(), 0);
                localParam.setEntsor(p.isEntsor());
                if (p.getParent() != null) localParam.setParent(p.getParent());
                if (p.getParent() != null
                        && p.getParent().getSupertype() == C_SUPERTYPE.TUPLE_SUPERTYPE) {
                    localParam.setIndex(nVar);
                    nVar += p.getParent().getFieldCount();
                } else {
                    localParam.setIndex(nVar++);
                }
                TS.inserir(p.getText(), localParam);
            }
        }

        Vector<Long> funcCode = new Vector<>();

        if (ctx.var_declaration_block() != null) {
            ReturnStruct varRs = visit(ctx.var_declaration_block());
            funcCode.addAll(varRs.code);
        }

        for (LANSetParser.SentenceContext s : ctx.sentence())
            funcCode.addAll(visit(s).code);

        funcCode.add(program.RETURN);

        program.addFunctionCode(actionReg.getIndex(), mainStackSize, nVar, funcCode);

        TS = savedTS;
        nVar = savedNVar;
        return new ReturnStruct();
    }

    @Override
    public ReturnStruct visitFunction_definition(LANSetParser.Function_definitionContext ctx) {
        String name = ctx.TK_IDENTIFIER().getText();
        int line = ctx.TK_IDENTIFIER().getSymbol().getLine();
        C_TYPE declaredReturnType = C_TYPE.fromString(ctx.TK_BASETYPE().getText());

        Registre funcReg = TS.obtenir(name);
        if (funcReg == null || funcReg.getSupertype() != C_SUPERTYPE.FUNCTION_SUPERTYPE) {
            errorSemantic = true;
            System.err.println("Semantic error at line " + line
                    + ": function '" + name + "' is defined but not declared.");
            return new ReturnStruct();
        }

        if (funcReg.getType() != declaredReturnType) {
            errorSemantic = true;
            System.err.println("Semantic error at line " + line
                    + ": function '" + name + "' declared with return type "
                    + funcReg.getType() + " but defined with " + declaredReturnType);
            return new ReturnStruct();
        }

        SymTable<Registre> savedTS = TS;
        Long savedNVar = nVar;
        TS = new SymTable<>(savedTS);
        nVar = 0L;

        List<Registre> params = funcReg.getParams();
        if (params != null) {
            for (Registre p : params) {
                Registre localParam = new Registre(p.getText(), C_SUPERTYPE.VARIABLE_SUPERTYPE,
                        p.getType(), p.getLine(), 0);
                localParam.setEntsor(p.isEntsor());
                if (p.getParent() != null) localParam.setParent(p.getParent());
                if (p.getParent() != null
                        && p.getParent().getSupertype() == C_SUPERTYPE.TUPLE_SUPERTYPE) {
                    localParam.setIndex(nVar);
                    nVar += p.getParent().getFieldCount();
                } else {
                    localParam.setIndex(nVar++);
                }
                TS.inserir(p.getText(), localParam);
            }
        }

        Vector<Long> funcCode = new Vector<>();

        if (ctx.var_declaration_block() != null) {
            ReturnStruct varRs = visit(ctx.var_declaration_block());
            funcCode.addAll(varRs.code);
        }

        for (LANSetParser.SentenceContext s : ctx.sentence())
            funcCode.addAll(visit(s).code);

        ReturnStruct retRs = visit(ctx.expr());
        funcCode.addAll(retRs.code);

        C_TYPE exprType = ctx.expr().typ;
        boolean needsPromotion = (declaredReturnType == C_TYPE.FLOAT_TYPE
                && exprType == C_TYPE.INT_TYPE);

        if (exprType != declaredReturnType && !needsPromotion) {
            errorSemantic = true;
            Companion.typeMismatchError(exprType, declaredReturnType, ctx.expr().line);
        } else {
            if (needsPromotion) funcCode.add(program.I2F);
            if (declaredReturnType == C_TYPE.FLOAT_TYPE)
                funcCode.add(program.FRETURN);
            else
                funcCode.add(program.IRETURN);
        }

        program.addFunctionCode(funcReg.getIndex(), mainStackSize, nVar, funcCode);

        TS = savedTS;
        nVar = savedNVar;
        return new ReturnStruct();
    }

    @Override
    public ReturnStruct visitSentence(LANSetParser.SentenceContext ctx) {
        ReturnStruct rs = visitChildren(ctx);
        if (ctx.function_call() != null) {
            String fname = ctx.function_call().TK_IDENTIFIER().getText();
            Registre funcReg = TS.obtenir(fname);
            if (funcReg != null
                    && funcReg.getSupertype() == C_SUPERTYPE.FUNCTION_SUPERTYPE
                    && funcReg.getType() != C_TYPE.INVALID_TYPE) {
                rs.code.add(program.POP);
            }
        }
        return rs;
    }

    @Override
    public ReturnStruct visitAssignment(LANSetParser.AssignmentContext ctx) {
        ReturnStruct rsLval = visit(ctx.lval);
        ReturnStruct rsExpr = visit(ctx.e);
        rsLval.code.addAll(rsExpr.code);

        boolean needsPromotion = (ctx.lval.typ == C_TYPE.FLOAT_TYPE && ctx.e.typ == C_TYPE.INT_TYPE);

        if(ctx.lval.typ != ctx.e.typ && !needsPromotion){
            errorSemantic = true;
            Companion.typeMismatchError(ctx.lval.typ, ctx.e.typ, ctx.lval.line);
        }
        else{ //lval es un identificador existent, tipus variable i els tipus casen
            if(needsPromotion)
                rsLval.code.add(program.I2F);

            rsLval.code.add(ctx.lval.storeInstruction);

            if(ctx.lval.dir != null)
                rsLval.code.add(ctx.lval.dir);
        }
        return rsLval;
    }

    @Override
    public ReturnStruct visitLvalueTupleAccess(LANSetParser.LvalueTupleAccessContext ctx){
        ReturnStruct rs = visit(ctx.tuple_access());
        ctx.typ = ctx.tuple_access().typ;
        ctx.line = ctx.tuple_access().line;

        if (rs.dir != null && ctx.typ != C_TYPE.INVALID_TYPE) {
            ctx.dir = rs.dir;
            ctx.storeInstruction = (ctx.typ == C_TYPE.FLOAT_TYPE)
                    ? program.FSTORE : program.ISTORE;
        } else if (!errorSemantic) {
            errorSemantic = true;
        }

        return new ReturnStruct();
    }

    @Override
    public ReturnStruct visitLvalueVectorAccess(LANSetParser.LvalueVectorAccessContext ctx){
        ReturnStruct rs = visit(ctx.vector_access());
        ctx.typ = ctx.vector_access().typ;
        ctx.line = ctx.vector_access().line;

        if(ctx.typ == C_TYPE.FLOAT_TYPE)
            ctx.storeInstruction = program.FASTORE;
        else
            ctx.storeInstruction = program.IASTORE;

        return rs;
    }

    @Override
    public ReturnStruct visitLvalueId(LANSetParser.LvalueIdContext ctx){

        Registre reg = TS.obtenir(ctx.id.getText());
        ctx.typ = reg == null ? C_TYPE.INVALID_TYPE : reg.getType();
        ctx.line = ctx.id.getLine();

        if(reg == null){
            ctx.dir = -1L;
            errorSemantic = true;
            Companion.undefinedIdentifierError(ctx.id.getText(), ctx.id.getLine());
            return new ReturnStruct();
        }
        if(reg.getSupertype() != C_SUPERTYPE.VARIABLE_SUPERTYPE){
            ctx.dir = -1L;
            errorSemantic = true;
            Companion.identifierIsNotAVariableError(ctx.id.getText(), ctx.id.getLine());
            return new ReturnStruct();
        }

        if (reg.isEntsor()) {
            // entsor param lives in a single-element array; route the store through IASTORE/FASTORE
            ReturnStruct rs = new ReturnStruct();
            rs.code.add(program.ALOAD);
            rs.code.add(reg.getIndex());
            rs.code.add(program.ICONST_0);
            ctx.storeInstruction = (ctx.typ == C_TYPE.FLOAT_TYPE) ? program.FASTORE : program.IASTORE;
            ctx.dir = null;
            return rs;
        }

        ctx.dir = reg.getIndex();
        ctx.storeInstruction = (ctx.typ == C_TYPE.FLOAT_TYPE) ? program.FSTORE : program.ISTORE;
        return new ReturnStruct();
    }

    @Override
    public ReturnStruct visitConditional(LANSetParser.ConditionalContext ctx) {
        ReturnStruct rs = visit(ctx.expr());
        Vector<Long> c1Code = new Vector<>();
        Vector<Long> c2Code = new Vector<>();

        for (LANSetParser.SentenceContext sentence: ctx.sentence())
            c1Code.addAll(visit(sentence).code);
        for (LANSetParser.Else_sentenceContext sentence: ctx.else_sentence())
            c2Code.addAll(visit(sentence).code);

        if(ctx.expr().typ != C_TYPE.BOOL_TYPE){
            errorSemantic=true;
            Companion.typeMismatchError2("*expressio*", ctx.expr().line, ctx.expr().typ.toString(), C_TYPE.BOOL_TYPE);
        }
        else{ //no error, codegen
            rs.code.add(program.IFEQ); //if false, jumps to else (c1.size()+6)

            Long jump = 2L + c1Code.size() + 3L + 1L; //if condition is false, jump to c2 (6 = ifjump1+ifjump2+goto+goto1+goto2+1)
            rs.code.add(program.nByte(jump,2));
            rs.code.add(program.nByte(jump,1));
            rs.code.addAll(c1Code);

            jump = c2Code.size()+3L; //if we're on the end of c1, skip c2 (3 = goto1 + goto2 + 1)
            rs.code.add(program.GOTO);
            rs.code.add(program.nByte(jump,2));
            rs.code.add(program.nByte(jump,1));
            rs.code.addAll(c2Code);
        }

        return rs;
    }

    @Override
    public ReturnStruct visitFor_loop(LANSetParser.For_loopContext ctx) {
        ReturnStruct rs = new ReturnStruct();
        Vector<Long> c1Code = new Vector<>();
        Vector<Long> forExpr = new Vector<>();

        ReturnStruct expr1Rs = visit(ctx.expr1);
        ReturnStruct expr2Rs = visit(ctx.expr2);

        Registre iterVarReg = TS.obtenir(ctx.id.getText());
        if(iterVarReg == null){
            errorSemantic = true;
            Companion.undefinedIdentifierError(ctx.id.getText(), ctx.id.getLine());
        }
        else if(iterVarReg.getSupertype() != C_SUPERTYPE.VARIABLE_SUPERTYPE){
            errorSemantic = true;
            Companion.identifierIsNotAVariableError(ctx.id.getText(), ctx.id.getLine());
        }
        else if(iterVarReg.getType() != C_TYPE.INT_TYPE){
            errorSemantic = true;
            Companion.typeMismatchError2(ctx.id.getText(), ctx.id.getLine(), iterVarReg.getType().toString(), C_TYPE.INT_TYPE);
        }

        if(ctx.expr1.typ != C_TYPE.INT_TYPE){
            errorSemantic=true;
            Companion.typeMismatchError2("*expressio*", ctx.expr1.line, ctx.expr1.typ.toString(), C_TYPE.INT_TYPE);
        }

        if(ctx.expr2.typ != C_TYPE.INT_TYPE){
            errorSemantic=true;
            Companion.typeMismatchError2("*expressio*", ctx.expr2.line, ctx.expr2.typ.toString(), C_TYPE.INT_TYPE);
        }

        for(LANSetParser.SentenceContext s : ctx.sentence()) {
            ReturnStruct sentenceRs = visit(s);
            c1Code.addAll(sentenceRs.code);
        }

        if(!errorSemantic){
            Long indexPos = iterVarReg.getIndex();

            forExpr.add(program.ILOAD);
            forExpr.add(indexPos);
            forExpr.addAll(expr2Rs.code);
            forExpr.add(program.IF_ICMPGT); //comparar si it == expr2
            Long jump = (long) (c1Code.size() + 9);
            forExpr.add(program.nByte(jump,2)); //saltar al final de tot
            forExpr.add(program.nByte(jump,1));

            //inici: inicialitzar varIndex
            rs.code.addAll(expr1Rs.code);
            rs.code.add(program.ISTORE);
            rs.code.add(indexPos);

            //evaluar varIndex == fi
            rs.code.addAll(forExpr);
            //codi C1
            rs.code.addAll(c1Code);

            //i++
            rs.code.add(program.IINC);
            rs.code.add(indexPos);
            rs.code.add(1L);

            //tornar cap a dalt
            rs.code.add(program.GOTO);
            jump = -(long) (3 + c1Code.size() + forExpr.size());
            rs.code.add(program.nByte(jump,2));
            rs.code.add(program.nByte(jump,1));
        }

        return rs;
    }

    @Override
    public ReturnStruct visitWhile_loop(LANSetParser.While_loopContext ctx) {
        ReturnStruct rs = new ReturnStruct();
        Vector<Long> c1Code = new Vector<>();
        ReturnStruct exprRs = visit(ctx.expr());

        for(LANSetParser.SentenceContext s : ctx.sentence()) {
            ReturnStruct sentenceRs = visit(s);
            c1Code.addAll(sentenceRs.code);
        }

        if(ctx.expr().typ != C_TYPE.BOOL_TYPE){
            errorSemantic=true;
            Companion.typeMismatchError2("*expressio*", ctx.expr().line, ctx.expr().typ.toString(), C_TYPE.BOOL_TYPE);
        }
        else{ //no error, codegen
            rs.code.addAll(exprRs.code);

            rs.code.add(program.IFEQ); //if false, jumps to end of the while (c1.size()+6) (6 = ifjump1+ifjump2+goto+goto1+goto2+1)
            Long jump = 2L + c1Code.size() + 3L + 1L;
            rs.code.add(program.nByte(jump,2));
            rs.code.add(program.nByte(jump,1));
            rs.code.addAll(c1Code);

            jump = 0L-rs.code.size(); //jump to first instruction of expr, so -(c1.size + expr.code.size + 3) and also actual rs.code.size
            rs.code.add(program.GOTO);
            rs.code.add(program.nByte(jump,2));
            rs.code.add(program.nByte(jump,1));
        }
        
        return rs;
    }

    @Override
    public ReturnStruct visitFunction_call(LANSetParser.Function_callContext ctx) {
        String name = ctx.TK_IDENTIFIER().getText();
        int line = ctx.TK_IDENTIFIER().getSymbol().getLine();

        ctx.line = line;
        ctx.typ = C_TYPE.INVALID_TYPE;

        Registre funcReg = TS.obtenir(name);

        if (funcReg == null) {
            errorSemantic = true;
            Companion.undefinedIdentifierError(name, line);
            return new ReturnStruct();
        }

        if (funcReg.getSupertype() != C_SUPERTYPE.FUNCTION_SUPERTYPE
                && funcReg.getSupertype() != C_SUPERTYPE.ACTION_SUPERTYPE) {
            errorSemantic = true;
            System.err.println("Semantic error at line " + line + ": '"
                    + name + "' is not a function or action.");
            return new ReturnStruct();
        }

        ctx.typ = funcReg.getType();

        List<Registre> params = funcReg.getParams();
        List<LANSetParser.ExprContext> args = ctx.expr();

        int expectedCount = (params == null) ? 0 : params.size();
        if (expectedCount != args.size()) {
            errorSemantic = true;
            System.err.println("Semantic error at line " + line + ": '" + name
                    + "' expects " + expectedCount + " argument(s) but got " + args.size());
            return new ReturnStruct();
        }

        ReturnStruct rs = new ReturnStruct();
        Vector<Long> writeBackCode = new Vector<>();

        for (int i = 0; i < args.size(); i++) {
            Registre paramReg = params.get(i);
            C_TYPE paramType = paramReg.getType();
            boolean paramIsVector = (paramReg.getParent() != null
                    && paramReg.getParent().getSupertype() == C_SUPERTYPE.VECTOR_SUPERTYPE);
            boolean paramIsTuple = (paramReg.getParent() != null
                    && paramReg.getParent().getSupertype() == C_SUPERTYPE.TUPLE_SUPERTYPE);

            if (paramReg.isEntsor()) {
                String argVarName = extractSimpleIdentifier(args.get(i));
                if (argVarName == null) {
                    errorSemantic = true;
                    System.err.println("Semantic error at line " + line
                            + ": entsor argument must be a simple variable.");
                    return rs;
                }
                Registre argReg = TS.obtenir(argVarName);
                if (argReg == null || argReg.getSupertype() != C_SUPERTYPE.VARIABLE_SUPERTYPE
                        || !Companion.isBasetype(argReg.getType())) {
                    errorSemantic = true;
                    System.err.println("Semantic error at line " + line
                            + ": entsor argument '" + argVarName + "' must be a scalar variable.");
                    return rs;
                }
                if (argReg.getType() != paramType) {
                    errorSemantic = true;
                    Companion.typeMismatchError(argReg.getType(), paramType, args.get(i).line);
                    return rs;
                }
                boolean isFloat = (paramType == C_TYPE.FLOAT_TYPE);
                long tempSlot = nVar++;
                // Create single-element array and initialise with current arg value
                rs.code.add(program.ICONST_1);
                rs.code.add(program.NEWARRAY);
                rs.code.add(isFloat ? 6L : 10L);   // T_FLOAT=6, T_INT=10
                rs.code.add(program.ASTORE);
                rs.code.add(tempSlot);
                rs.code.add(program.ALOAD);
                rs.code.add(tempSlot);
                rs.code.add(program.ICONST_0);
                if (argReg.isEntsor()) {
                    // Arg is itself an entsor param: load from its array
                    rs.code.add(program.ALOAD);
                    rs.code.add(argReg.getIndex());
                    rs.code.add(program.ICONST_0);
                    rs.code.add(isFloat ? program.FALOAD : program.IALOAD);
                } else {
                    rs.code.add(isFloat ? program.FLOAD : program.ILOAD);
                    rs.code.add(argReg.getIndex());
                }
                rs.code.add(isFloat ? program.FASTORE : program.IASTORE);
                rs.code.add(program.ALOAD);
                rs.code.add(tempSlot);
                // Write-back after the call
                writeBackCode.add(program.ALOAD);
                writeBackCode.add(tempSlot);
                writeBackCode.add(program.ICONST_0);
                writeBackCode.add(isFloat ? program.FALOAD : program.IALOAD);
                if (argReg.isEntsor()) {
                    writeBackCode.add(program.ALOAD);
                    writeBackCode.add(argReg.getIndex());
                    writeBackCode.add(program.ICONST_0);
                    writeBackCode.add(program.SWAP);
                    writeBackCode.add(isFloat ? program.FASTORE : program.IASTORE);
                } else {
                    writeBackCode.add(isFloat ? program.FSTORE : program.ISTORE);
                    writeBackCode.add(argReg.getIndex());
                }
            } else if (paramIsVector) {
                String argVarName = extractSimpleIdentifier(args.get(i));
                if (argVarName == null) {
                    errorSemantic = true;
                    System.err.println("Semantic error at line " + line
                            + ": vector argument must be a simple variable.");
                    return rs;
                }
                Registre argReg = TS.obtenir(argVarName);
                if (argReg == null || argReg.getParent() == null
                        || argReg.getParent().getSupertype() != C_SUPERTYPE.VECTOR_SUPERTYPE) {
                    errorSemantic = true;
                    System.err.println("Semantic error at line " + line
                            + ": argument '" + argVarName + "' is not a vector variable.");
                    return rs;
                }
                rs.code.add(program.ALOAD);
                rs.code.add(argReg.getIndex());
            } else if (paramIsTuple) {
                String argVarName = extractSimpleIdentifier(args.get(i));
                if (argVarName == null) {
                    errorSemantic = true;
                    System.err.println("Semantic error at line " + line
                            + ": tuple argument must be a simple variable.");
                    return rs;
                }
                Registre argReg = TS.obtenir(argVarName);
                if (argReg == null || argReg.getParent() == null
                        || argReg.getParent().getSupertype() != C_SUPERTYPE.TUPLE_SUPERTYPE) {
                    errorSemantic = true;
                    System.err.println("Semantic error at line " + line
                            + ": argument '" + argVarName + "' is not a tuple variable.");
                    return rs;
                }
                if (!argReg.getParent().getText().equals(paramReg.getParent().getText())) {
                    errorSemantic = true;
                    System.err.println("Semantic error at line " + line
                            + ": tuple type mismatch: expected '"
                            + paramReg.getParent().getText() + "' but got '"
                            + argReg.getParent().getText() + "'.");
                    return rs;
                }
                List<Registre> fields = paramReg.getParent().getFields();
                for (int fi = 0; fi < fields.size(); fi++) {
                    if (fields.get(fi).getType() == C_TYPE.FLOAT_TYPE)
                        rs.code.add(program.FLOAD);
                    else
                        rs.code.add(program.ILOAD);
                    rs.code.add(argReg.getIndex() + fi);
                }
            } else {
                ReturnStruct argRs = visit(args.get(i));
                C_TYPE argType = args.get(i).typ;
                boolean promote = (paramType == C_TYPE.FLOAT_TYPE && argType == C_TYPE.INT_TYPE);

                if (argType != paramType && !promote) {
                    errorSemantic = true;
                    Companion.typeMismatchError(argType, paramType, args.get(i).line);
                    return rs;
                }

                rs.code.addAll(argRs.code);
                if (promote) rs.code.add(program.I2F);
            }
        }

        rs.code.add(program.INVOKESTATIC);
        bytecodeWriter.addLong(rs.code, funcReg.getIndex());
        rs.code.addAll(writeBackCode);

        return rs;
    }

    /** Extract the identifier name from a simple expr like "x" or "arr", or null if not simple. */
    private String extractSimpleIdentifier(LANSetParser.ExprContext expr) {
        try {
            LANSetParser.SubexprContext sub = expr.subexpr();
            if (sub == null) return null;
            if (!sub.logic_operators().isEmpty()) return null;
            LANSetParser.Term1Context t1 = sub.term1(0);
            if (t1.equality_operator() != null) return null;
            LANSetParser.Term2Context t2 = t1.leftTerm;
            if (!t2.addition_operators().isEmpty()) return null;
            LANSetParser.Term3Context t3 = t2.term3(0);
            if (!t3.multiplication_operators().isEmpty()) return null;
            LANSetParser.Term4Context t4 = t3.term4(0);
            if (t4.negation_operators() != null) return null;
            LANSetParser.Term5Context t5 = t4.term5();
            if (t5.direct_evaluation_expr() == null) return null;
            if (!(t5.direct_evaluation_expr() instanceof LANSetParser.DirectEvaluationIdContext))
                return null;
            return ((LANSetParser.DirectEvaluationIdContext) t5.direct_evaluation_expr())
                    .id.getText();
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public ReturnStruct visitRead_operation(LANSetParser.Read_operationContext ctx) {
        ReturnStruct rs = visit(ctx.lv); // setup code: may push arrayref+index for arrays/entsor

        C_TYPE typ = ctx.lv.typ;

        if (typ == C_TYPE.INVALID_TYPE)
            return rs; // error already reported by lvalue visitor

        if (Companion.processBaseType(typ) == C_TYPE.INVALID_TYPE) {
            errorSemantic = true;
            Companion.nonBasetypeReadingError("*lvalue*", typ, ctx.lv.line);
            return rs;
        }

        rs.code.add(program.INVOKESTATIC);
        switch (typ) {
            case CHAR_TYPE:  bytecodeWriter.addLong(rs.code, program.mGetChar);    break;
            case INT_TYPE:   bytecodeWriter.addLong(rs.code, program.mGetInt);     break;
            case FLOAT_TYPE: bytecodeWriter.addLong(rs.code, program.mGetFloat);   break;
            case BOOL_TYPE:  bytecodeWriter.addLong(rs.code, program.mGetBoolean); break;
            default: break;
        }

        rs.code.add(ctx.lv.storeInstruction);
        if (ctx.lv.dir != null)
            rs.code.add(ctx.lv.dir);

        return rs;
    }

    private ReturnStruct internal_write(List<LANSetParser.ExprContext> expressions){
        ReturnStruct rs = new ReturnStruct();
        for (LANSetParser.ExprContext expr: expressions) {
            ReturnStruct rsExpr = visit(expr);
            if(!(Companion.isBasetype(expr.typ) || expr.typ == C_TYPE.STRING_TYPE)){
                errorSemantic = true;
                Companion.writeOperationUnsupportedTypeError(expr.typ, expr.line);
            }
            else{
                rs.code.addAll(rsExpr.code);
                rs.code.addAll(bytecodeWriter.generateWriteCode(expr.typ));
            }
        }
        return rs;
    }

    @Override
    public ReturnStruct visitWrite_operation(LANSetParser.Write_operationContext ctx) {
        return internal_write(ctx.expr());
    }

    @Override
    public ReturnStruct visitWriteln_operation(LANSetParser.Writeln_operationContext ctx) {
        ReturnStruct rs = internal_write(ctx.expr());
        rs.code.add(program.LDC_W);
        rs.code.add(program.nByte(lineBreak,2));
        rs.code.add(program.nByte(lineBreak,1));
        rs.code.addAll(bytecodeWriter.generateWriteCode(C_TYPE.STRING_TYPE));
        return rs;
    }

    @Override
    public ReturnStruct visitExpr(LANSetParser.ExprContext ctx) {
        ReturnStruct rs;
        if(ctx.ternary() != null){
            rs = visit(ctx.ternary());
            ctx.typ = ctx.ternary().typ;
            ctx.line = ctx.ternary().line;
        }
        else{
            rs = visit(ctx.subexpr());
            ctx.typ = ctx.subexpr().typ;
            ctx.line = ctx.subexpr().line;
        }
        return rs;
    }

    @Override
    public ReturnStruct visitDirectEvaluationCv(LANSetParser.DirectEvaluationCvContext ctx) {
        ReturnStruct rs = visit(ctx.cv);
        ctx.typ = ctx.cv.typ;
        ctx.line = ctx.cv.line;
        return rs;
    }

    @Override
    public ReturnStruct visitDirectEvaluationId(LANSetParser.DirectEvaluationIdContext ctx) {
        ReturnStruct rs = new ReturnStruct();
        Registre var = TS.obtenir(ctx.id.getText());

        if(var == null){
            Companion.undefinedIdentifierError(ctx.id.getText(), ctx.id.getLine());
            ctx.typ = C_TYPE.INVALID_TYPE;
            errorSemantic = true;
        }
        else {
            ctx.typ = var.getType();
            if(var.getSupertype() == C_SUPERTYPE.VARIABLE_SUPERTYPE){
                C_TYPE varType = var.getType();
                if(Companion.isBasetype(varType)){
                    if (var.isEntsor()) {
                        rs.code.add(program.ALOAD);
                        rs.code.add(var.getIndex());
                        rs.code.add(program.ICONST_0);
                        rs.code.add(varType == C_TYPE.FLOAT_TYPE ? program.FALOAD : program.IALOAD);
                    } else if(varType == C_TYPE.FLOAT_TYPE) {
                        rs.code.add(program.FLOAD);
                        rs.code.add(var.getIndex());
                    } else {
                        rs.code.add(program.ILOAD);
                        rs.code.add(var.getIndex());
                    }
                } else {
                    errorSemantic = true;
                    System.err.println("Semantic error at line " + ctx.id.getLine()
                            + ": cannot use composite variable '" + ctx.id.getText()
                            + "' directly. Access its fields instead.");
                }
            }
            else if (var.getSupertype() == C_SUPERTYPE.CONSTANT_SUPERTYPE){
                Long constDir = var.getIndex();
                rs.code.add(program.LDC_W);
                rs.code.add(program.nByte(constDir,2));
                rs.code.add(program.nByte(constDir,1));
            }
            else {
                ctx.typ = C_TYPE.INVALID_TYPE;
                System.err.println("Error at line: " + ctx.line + ": Use of identifier \'" + ctx.id.getText() +"\' is not allowed here.");
                errorSemantic = true;
            }
        }

        ctx.line = ctx.id.getLine();
        return rs;
    }

    @Override
    public ReturnStruct visitDirectEvaluationTuple(LANSetParser.DirectEvaluationTupleContext ctx) {
        ReturnStruct rs = visit(ctx.tuple_access());
        ctx.typ = ctx.tuple_access().typ;
        ctx.line = ctx.tuple_access().line;
        if (rs.dir != null && ctx.typ != C_TYPE.INVALID_TYPE) {
            ReturnStruct loadRs = new ReturnStruct();
            if (ctx.typ == C_TYPE.FLOAT_TYPE)
                loadRs.code.add(program.FLOAD);
            else
                loadRs.code.add(program.ILOAD);
            loadRs.code.add(rs.dir);
            return loadRs;
        }
        return rs;
    }

    @Override
    public ReturnStruct visitDirectEvaluationVector(LANSetParser.DirectEvaluationVectorContext ctx) {
        ReturnStruct rs = visit(ctx.vector_access());
        ctx.typ = ctx.vector_access().typ;
        ctx.line = ctx.vector_access().line;
        if(ctx.typ == C_TYPE.FLOAT_TYPE)
            rs.code.add(program.FALOAD);
        else
            rs.code.add(program.IALOAD);

        return rs;
    }

    @Override
    public ReturnStruct visitDirectEvaluationFunction(LANSetParser.DirectEvaluationFunctionContext ctx) {
        ReturnStruct rs = visit(ctx.function_call());
        ctx.typ = ctx.function_call().typ;
        ctx.line = ctx.function_call().line;
        return rs;
    }

    @Override
    public ReturnStruct visitConstant_value(LANSetParser.Constant_valueContext ctx) {
        ReturnStruct rs;
        if(ctx.b != null){ //is basetype
            rs = visit(ctx.b);
            ctx.typ = ctx.b.typ;
            ctx.line = ctx.b.line;
        }
        else{
            rs = new ReturnStruct();
            ctx.typ = C_TYPE.STRING_TYPE;
            ctx.line = ctx.s.getLine();

            Long str = program.addConstant(BYTECODE_STRINGTYPE, ctx.s.getText().substring(1,ctx.s.getText().length()-1));
            rs.code.add(program.LDC_W);
            rs.code.add(program.nByte(str,2));
            rs.code.add(program.nByte(str,1));
        }
        return rs;
    }

    @Override
    public ReturnStruct visitTuple_access(LANSetParser.Tuple_accessContext ctx) {
        ReturnStruct rs = new ReturnStruct();
        String varName = ctx.TK_IDENTIFIER(0).getText();
        String fieldName = ctx.TK_IDENTIFIER(1).getText();
        ctx.line = ctx.TK_IDENTIFIER(0).getSymbol().getLine();
        ctx.typ = C_TYPE.INVALID_TYPE;

        Registre varReg = TS.obtenir(varName);
        if (varReg == null) {
            errorSemantic = true;
            Companion.undefinedIdentifierError(varName, ctx.line);
            return rs;
        }

        Registre tupleType = varReg.getParent();
        if (tupleType == null || tupleType.getSupertype() != C_SUPERTYPE.TUPLE_SUPERTYPE) {
            errorSemantic = true;
            System.err.println("Semantic error at line " + ctx.line
                    + ": '" + varName + "' is not a tuple variable.");
            return rs;
        }

        List<Registre> fields = tupleType.getFields();
        int fieldOffset = -1;
        C_TYPE fieldType = C_TYPE.INVALID_TYPE;
        for (int i = 0; i < fields.size(); i++) {
            if (fields.get(i).getText().equals(fieldName)) {
                fieldOffset = i;
                fieldType = fields.get(i).getType();
                break;
            }
        }

        if (fieldOffset == -1) {
            errorSemantic = true;
            System.err.println("Semantic error at line "
                    + ctx.TK_IDENTIFIER(1).getSymbol().getLine()
                    + ": tuple type '" + tupleType.getText()
                    + "' has no field '" + fieldName + "'.");
            return rs;
        }

        ctx.typ = fieldType;
        rs.dir = varReg.getIndex() + fieldOffset;
        return rs;
    }

    @Override
    public ReturnStruct visitVector_access(LANSetParser.Vector_accessContext ctx) {
        ReturnStruct rs = new ReturnStruct();
        Registre vecVarReg = TS.obtenir(ctx.vecVar.getText());
        ctx.typ = vecVarReg == null ? C_TYPE.INVALID_TYPE : vecVarReg.getType();
        ctx.line = ctx.vecVar.getLine();

        if(vecVarReg == null){
            errorSemantic = true;
            Companion.undefinedIdentifierError(ctx.vecVar.getText(), ctx.vecVar.getLine());
        }
        else if(vecVarReg.getSupertype() != C_SUPERTYPE.VARIABLE_SUPERTYPE || vecVarReg.getParent() == null){
            errorSemantic = true;
            System.err.println(String.format("Error at line %d. %s was expected to be a vector variable but was a %s %s",
                    ctx.vecVar.getLine(), ctx.vecVar.getText(), vecVarReg.getType(), vecVarReg.getSupertype()));
        }
        else if(vecVarReg.getParent().getSupertype() != C_SUPERTYPE.VECTOR_SUPERTYPE){
            errorSemantic = true;
            System.err.println(String.format("Error at line %d. %s was expected to be a vector variable but was a %s variable",
                    ctx.vecVar.getLine(), ctx.vecVar.getText(), vecVarReg.getParent().getSupertype()));
        }
        else{
            ReturnStruct rsExpr = visit(ctx.expr());

            if(ctx.expr().typ != C_TYPE.INT_TYPE){
                errorSemantic = true;
                System.err.println(String.format("Error at line %d. Index expression of vector access must be of type integer but was %s",
                        ctx.expr().line, ctx.expr().typ.toString()));
            }
            else{
                rs.code.add(program.ALOAD); //push arrayref into operand stack
                rs.code.add(vecVarReg.getIndex());
                rs.code.addAll(rsExpr.code); //push index of the array
                int start = vecVarReg.getParent().getVecStart();
                if (start != 0) { // subtract inici offset
                    rs.code.add(program.BIPUSH);
                    rs.code.add((long) start);
                    rs.code.add(program.ISUB);
                }
            }
        }

        return rs;
    }

    @Override
    public ReturnStruct visitTernary(LANSetParser.TernaryContext ctx) {
        ReturnStruct rs = visit(ctx.condition);
        ctx.line = ctx.condition.line;
        if(ctx.condition.typ != C_TYPE.BOOL_TYPE){
            errorSemantic=true;
            Companion.typeMismatchError(ctx.condition.typ, C_TYPE.BOOL_TYPE, ctx.condition.line);
        }

        ReturnStruct rsE1 = visit(ctx.e1);
        ctx.typ = ctx.e1.typ;

        ReturnStruct rsE2 = visit(ctx.e2);
        boolean e1fcast = false, e2fcast = false;

        if(ctx.e1.typ == C_TYPE.FLOAT_TYPE && ctx.e2.typ == C_TYPE.INT_TYPE) {
            e2fcast = true;
            ctx.typ = C_TYPE.FLOAT_TYPE;
        } //(dolar)e2.typ = C_TYPE.FLOAT_TYPE; //to real promotion
        else if(ctx.e1.typ == C_TYPE.INT_TYPE && ctx.e2.typ == C_TYPE.FLOAT_TYPE) {
            e1fcast = true;
            ctx.typ = C_TYPE.FLOAT_TYPE;
        } //(dolar)e1 b.typ = C_TYPE.FLOAT_TYPE; //to real promotion
        else if(ctx.e1.typ != ctx.e2.typ){ //Neither of these are real
            errorSemantic = true;
            Companion.ternaryTypeMismatchError(ctx.e1.typ, ctx.e2.typ, ctx.condition.line);
        }

        if(!errorSemantic){
            rs.code.add(program.IFEQ); //if false, jumps to e2 (e1.size()+6)
            Long jump = 2L + rsE1.code.size() + 1L + 3L + 1L; //if condition is false, jump to e2 (6 = ifjump1+ifjump2+i2f+goto+goto1+goto2+1)
            rs.code.add(program.nByte(jump,2));
            rs.code.add(program.nByte(jump,1));
            rs.code.addAll(rsE1.code);
            if(e1fcast)
                rs.code.add(program.I2F);
            else
                rs.code.add(program.NOP);

            jump = 2L + rsE2.code.size() + 1L + 1L; //if we're on the end of e1, skip e2 + 4 (gotoinstr + goto1 + goto2 + i2f + 1)
            rs.code.add(program.GOTO);
            rs.code.add(program.nByte(jump,2));
            rs.code.add(program.nByte(jump,1));
            rs.code.addAll(rsE2.code);
            if(e2fcast)
                rs.code.add(program.I2F);
            else
                rs.code.add(program.NOP);
        }

        return rs;
    }

    @Override
    public ReturnStruct visitSubexpr(LANSetParser.SubexprContext ctx) {
        ReturnStruct rs = visit(ctx.t1);
        ctx.typ = ctx.t1.typ;
        ctx.line = ctx.t1.line;
        for(int i=0;i<ctx.logic_operators().size();i++){
            LANSetParser.Logic_operatorsContext operator = ctx.logic_operators(i);
            visit(operator);
            if(i == 0){ //if there's at least one operation, typecheck of t1 is needed
                if(ctx.t1.typ != C_TYPE.BOOL_TYPE){
                    errorSemantic = true;
                    Companion.operatorTypeMismatchError(ctx.t1.typ, operator.text, operator.line, C_TYPE.BOOL_TYPE);
                }
            }
            LANSetParser.Term1Context t2 = ctx.term1(i+1);
            ReturnStruct rsT2 = visit(t2);
            if(ctx.t1.typ != C_TYPE.BOOL_TYPE){ //check if the right operand is boolean
                errorSemantic = true;
                Companion.operatorTypeMismatchError(t2.typ, operator.text, operator.line, C_TYPE.BOOL_TYPE);
            }
            else{ //no error, short-circuit evaluation
                // DUP; IFEQ/IFNE skip; POP; [right]; GOTO end; skip/end:
                long rightSize = rsT2.code.size();
                long jump1 = 3L + 1L + rightSize + 3L; // to skip_label
                long jump2 = 3L;                        // to end_label

                rs.code.add(program.DUP);
                rs.code.add(operator.tk_type == TK_AND ? program.IFEQ : program.IFNE);
                rs.code.add(program.nByte(jump1, 2));
                rs.code.add(program.nByte(jump1, 1));
                rs.code.add(program.POP);
                rs.code.addAll(rsT2.code);
                rs.code.add(program.GOTO);
                rs.code.add(program.nByte(jump2, 2));
                rs.code.add(program.nByte(jump2, 1));
                // skip_label and end_label both land here
            }
        }

        return rs;
    }

    @Override
    public ReturnStruct visitLogic_operators(LANSetParser.Logic_operatorsContext ctx) {
        ctx.text = ctx.tk.getText();
        ctx.tk_type = ctx.tk.getType();
        ctx.line = ctx.tk.getLine();
        return null;
    }

    @Override
    public ReturnStruct visitTerm1(LANSetParser.Term1Context ctx) {

        LANSetParser.Term2Context leftTerm = ctx.leftTerm;
        ReturnStruct rs = visit(leftTerm);
        ctx.line = leftTerm.line;
        ctx.typ = leftTerm.typ;

        LANSetParser.Equality_operatorContext operator = ctx.equality_operator();
        if(operator != null){
            visit(operator);
            ctx.typ = C_TYPE.BOOL_TYPE;
            //Todo: We should be able to simplify checking, some it's likely redundant
            if(operator.tk_type == TK_EQUALS || operator.tk_type == TK_NEQUALS){
                if(!Companion.isBasetype(leftTerm.typ)){
                    errorSemantic = true;
                    Companion.operatorTypeMismatchError(leftTerm.typ, operator.text, operator.line, "basic type");
                }
            }
            else if(!Companion.isNumberType(leftTerm.typ)){ //other operations only work on integer or real numbers
                errorSemantic = true;
                Companion.operatorTypeMismatchError(leftTerm.typ, operator.text, operator.line,
                        C_TYPE.INT_TYPE + " or " + C_TYPE.FLOAT_TYPE);
            }

            LANSetParser.Term2Context rightTerm = ctx.rightTerm;
            ReturnStruct rsRightTerm = visit(rightTerm);

            boolean leftTermIsNumber = Companion.isNumberType(leftTerm.typ);
            boolean rightTermIsNumber = Companion.isNumberType(rightTerm.typ);
            boolean atLeastOneIsNumber = leftTermIsNumber || rightTermIsNumber;
            boolean bothAreNumbers = leftTermIsNumber && rightTermIsNumber;
            if(atLeastOneIsNumber && !bothAreNumbers){
                errorSemantic = true;
                Companion.comparisonNotAllowed(leftTerm.line, leftTerm.typ, rightTerm.typ);
            }
            else if(atLeastOneIsNumber){ //bothAreNumbers is implied
                if (leftTerm.typ == C_TYPE.INT_TYPE && rightTerm.typ == C_TYPE.INT_TYPE) {
                    bytecodeWriter.compareIntegerTypes(rs.code, operator, rsRightTerm.code);
                }
                else{
                    if(leftTerm.typ != C_TYPE.FLOAT_TYPE) rs.code.add(program.I2F);
                    rs.code.addAll(rsRightTerm.code);
                    if(rightTerm.typ != C_TYPE.FLOAT_TYPE) rs.code.add(program.I2F);

                    bytecodeWriter.compareFloatTypes(rs.code, operator);
                }
            }
            else if(leftTerm.typ == rightTerm.typ){ //some day characters and booleans will use more appropiate types
                bytecodeWriter.compareIntegerTypes(rs.code, operator, rsRightTerm.code);
            }
            else{
                errorSemantic = true;
                Companion.comparisonNotAllowed(leftTerm.line, leftTerm.typ, rightTerm.typ);
            }
        }

        return rs;
    }

    @Override
    public ReturnStruct visitEquality_operator(LANSetParser.Equality_operatorContext ctx) {
        ctx.text = ctx.tk.getText();
        ctx.tk_type = ctx.tk.getType();
        ctx.line = ctx.tk.getLine();
        return null;
    }

    @Override
    public ReturnStruct visitTerm2(LANSetParser.Term2Context ctx) {
        C_TYPE leftType;

        ReturnStruct rs = visit(ctx.t1);
        ctx.line = ctx.t1.line;
        leftType = ctx.t1.typ;

        for(int i=0;i<ctx.addition_operators().size();i++) {
            LANSetParser.Addition_operatorsContext operator = ctx.addition_operators(i);
            visit(operator);

            if(i == 0) //first left operand found, typecheck needed
                if(!Companion.isNumberType(leftType)){
                    errorSemantic = true;
                    Companion.operatorTypeMismatchError(ctx.t1.typ, operator.text, operator.line, C_TYPE.INT_TYPE + " or " + C_TYPE.FLOAT_TYPE);
                    //$leftType = C_TYPE.INT_TYPE; //typing error, propagate less restrictive type in order to continue semantic analysis
                }

            LANSetParser.Term3Context t2 = ctx.term3(i + 1);
            ReturnStruct rsT2 = visit(t2);

            if(t2.typ == C_TYPE.FLOAT_TYPE){ //if t2 is float type, integer promotion may be needed

                if(leftType == C_TYPE.INT_TYPE) rs.code.add(program.I2F);
                rs.code.addAll(rsT2.code); //right operand

                if(operator.tk_type == TK_SUM) rs.code.add(program.FADD);
                else rs.code.add(program.FSUB);

                leftType = C_TYPE.FLOAT_TYPE;
            }
            else if (t2.typ == C_TYPE.INT_TYPE){ //if t2 is integer, the result depends on leftType.

                rs.code.addAll(rsT2.code); //right operand

                if(leftType == C_TYPE.FLOAT_TYPE){
                    rs.code.add(program.I2F);
                    if(operator.tk_type == TK_SUM) rs.code.add(program.FADD);
                    else rs.code.add(program.FSUB);
                }
                else{
                    if(operator.tk_type == TK_SUM) rs.code.add(program.IADD);
                    else rs.code.add(program.ISUB);
                }
            }
            else{ //typing error
                errorSemantic = true;
                Companion.operatorTypeMismatchError(t2.typ, operator.text, operator.line, C_TYPE.INT_TYPE + " or " + C_TYPE.FLOAT_TYPE);
                leftType = C_TYPE.INT_TYPE; //typing error, propagate less restrictive type in order to continue semantic analysis
            }
        }

        ctx.typ = leftType;
        return rs;
    }

    @Override
    public ReturnStruct visitAddition_operators(LANSetParser.Addition_operatorsContext ctx) {
        ctx.text = ctx.tk.getText();
        ctx.tk_type = ctx.tk.getType();
        ctx.line = ctx.tk.getLine();
        return null;
    }

    @Override
    public ReturnStruct visitTerm3(LANSetParser.Term3Context ctx) {
        C_TYPE leftType;
        ReturnStruct rs = visit(ctx.t1);
        leftType = ctx.t1.typ;
        for(int i=0;i<ctx.multiplication_operators().size();i++) {
            LANSetParser.Multiplication_operatorsContext operator = ctx.multiplication_operators(i);
            visit(operator); //cal?

            LANSetParser.Term4Context t2 = ctx.term4(i + 1);
            ReturnStruct rsT2 = visit(t2);

            if( (operator.tk_type == TK_INTDIV || operator.tk_type == TK_MODULO) ){ // integer division or modulo
                if( t2.typ != C_TYPE.INT_TYPE ){ //if t2 it's not an integer
                    errorSemantic = true;
                    Companion.operatorTypeMismatchError(t2.typ, operator.text, operator.line, C_TYPE.INT_TYPE);
                }
                else if( leftType != C_TYPE.INT_TYPE ){ //if left operand is not an integer
                    errorSemantic = true;
                    Companion.operatorTypeMismatchError(leftType, operator.text, operator.line, C_TYPE.INT_TYPE);
                }
                else{ //no error
                    rs.code.addAll(rsT2.code); //right operand

                    if(operator.tk_type == TK_INTDIV) rs.code.add(program.IDIV);
                    else rs.code.add(program.IREM);
                }

                leftType = C_TYPE.INT_TYPE;
            }
            else{ //real division and multiplication
                boolean errorLocal = false;

                if(!Companion.isNumberType(t2.typ)){
                    errorSemantic = true;
                    errorLocal = true;
                    Companion.operatorTypeMismatchError(t2.typ, operator.text, operator.line, C_TYPE.INT_TYPE + " or " + C_TYPE.FLOAT_TYPE);
                }

                if(!Companion.isNumberType(leftType)){
                    errorSemantic = true;
                    errorLocal = true;
                    Companion.operatorTypeMismatchError(leftType, operator.text, operator.line, C_TYPE.INT_TYPE + " or " + C_TYPE.FLOAT_TYPE);
                }

                if(operator.tk_type == TK_DIV) {
                    if(leftType == C_TYPE.INT_TYPE) rs.code.add(program.I2F);
                    rs.code.addAll(rsT2.code); //right operand
                    if(t2.typ == C_TYPE.INT_TYPE) rs.code.add(program.I2F);
                    rs.code.add(program.FDIV);

                    leftType = C_TYPE.FLOAT_TYPE; //division always spits a real number.
                }
                else{ //multiplication
                    if(t2.typ == C_TYPE.INT_TYPE && leftType == C_TYPE.INT_TYPE) {
                        rs.code.addAll(rsT2.code); //right operand
                        rs.code.add(program.IMUL);

                        leftType = C_TYPE.INT_TYPE; //if both are integer type
                    }
                    else if(!errorLocal){

                        if(leftType == C_TYPE.INT_TYPE) rs.code.add(program.I2F);
                        rs.code.addAll(rsT2.code); //right operand
                        if(t2.typ == C_TYPE.INT_TYPE) rs.code.add(program.I2F);
                        rs.code.add(program.FMUL);

                        leftType = C_TYPE.FLOAT_TYPE; //at least one of them is real, and the other is real or integer
                    }
                    else leftType = C_TYPE.INT_TYPE;//typing error, propagate less restrictive type in order to continue semantic analysis
                }
            }
        }
        ctx.typ = leftType;
        ctx.line = ctx.t1.line;
        return rs;
    }

    @Override
    public ReturnStruct visitMultiplication_operators(LANSetParser.Multiplication_operatorsContext ctx) {
        ctx.text = ctx.tk.getText();
        ctx.tk_type = ctx.tk.getType();
        ctx.line = ctx.tk.getLine();
        return null;
    }

    @Override
    public ReturnStruct visitTerm4(LANSetParser.Term4Context ctx) {
        LANSetParser.Term5Context term5 = ctx.term5();
        ReturnStruct rs = visit(term5);
        LANSetParser.Negation_operatorsContext operator = ctx.negation_operators();
        if(operator != null){
            visit(operator);
            if(operator.tk_type == TK_INVERT && !Companion.isNumberType(term5.typ)){
                errorSemantic = true;
                Companion.operatorTypeMismatchError(term5.typ, operator.text, term5.line, C_TYPE.INT_TYPE + " or " + C_TYPE.FLOAT_TYPE);
            }
            else if (operator.tk_type == KW_NO && term5.typ != C_TYPE.BOOL_TYPE){
                errorSemantic = true;
                Companion.operatorTypeMismatchError(term5.typ, operator.text, term5.line, C_TYPE.BOOL_TYPE);
            }
            else{
                if(operator.tk_type == KW_NO){
                    rs.code.add(program.ICONST_1);
                    rs.code.add(program.IXOR); //1 xor any = !any
                }
                else{ //KW_INVERT
                    if(term5.typ == C_TYPE.INT_TYPE)
                        rs.code.add(program.INEG);
                    else
                        rs.code.add(program.FNEG);
                }
            }
        }
        ctx.typ = term5.typ;
        ctx.line = term5.line;
        return rs;
    }

    @Override
    public ReturnStruct visitNegation_operators(LANSetParser.Negation_operatorsContext ctx) {
        ReturnStruct rs = new ReturnStruct();
        ctx.text = ctx.tk.getText();
        ctx.tk_type = ctx.tk.getType();
        return rs;
    }

    @Override
    public ReturnStruct visitTerm5(LANSetParser.Term5Context ctx) {
        ReturnStruct rs;
        LANSetParser.Direct_evaluation_exprContext directEvalExpr = ctx.direct_evaluation_expr();
        LANSetParser.ExprContext expr = ctx.expr();
        if(directEvalExpr != null){
            rs = visit(directEvalExpr);
            ctx.typ = directEvalExpr.typ;
            ctx.line = directEvalExpr.line;
        }
        else{
            rs = visit(expr);
            ctx.typ = expr.typ;
            ctx.line = expr.line;
        }
        return rs;
    }

    /////////////////////////////////////////////////////////////////////////////////////////////

    private int visitCount = 0;
    @Override
    public ReturnStruct visit(ParseTree parseTree) {
        visitCount++;
        return parseTree.accept(this);
    }

    @Override
    //TODO investigate
    public ReturnStruct visitTerminal(TerminalNode node) {
        return this.defaultResult();
    }

    @Override
    //TODO investigate
    public ReturnStruct visitErrorNode(ErrorNode node) {
        return this.defaultResult();
    }

    @Override
    public ReturnStruct defaultResult(){
        return new ReturnStruct();
    }

    @Override
    protected ReturnStruct aggregateResult(ReturnStruct aggregate, ReturnStruct nextResult) {
        aggregate.code.addAll(nextResult.code);
        return aggregate;
    }

    @Override
    protected boolean shouldVisitNextChild(RuleNode node, ReturnStruct currentResult) {
        return true; //TODO: Can we optimize?
    }

    //TODO move some variables?
    private SymTable<Registre> TS = new SymTable<Registre>(100);
    private Bytecode program;
    private BytecodeWriter bytecodeWriter;
    private Long lineBreak;
    private Long nVar = 1L;
    private boolean errorSemantic;

    //constants
    private static final Long mainStackSize = 500L;

    //non static methods
    private void registerBasetypeVariable(C_TYPE type, Token id){
        TS.inserir(id.getText(), new Registre(id.getText(), C_SUPERTYPE.VARIABLE_SUPERTYPE, type, id.getLine(), id.getCharPositionInLine()));
    }

    private void registerAlias(Token id, Token type){
        C_TYPE bType = Companion.processBaseType(C_TYPE.fromString(type.getText())); //We cannot use cTypeFromTokenID here
        Registre r = new Registre(id.getText(), C_SUPERTYPE.ALIAS_SUPERTYPE, bType, id.getLine(), id.getCharPositionInLine());
        TS.inserir(id.getText(), r);
    }

    private Registre registerConstant(Token id, Token type){
        C_TYPE bType = Companion.processBaseType(C_TYPE.fromString(type.getText()));
        Registre r = new Registre(id.getText(), C_SUPERTYPE.CONSTANT_SUPERTYPE, bType, id.getLine(), id.getCharPositionInLine());
        TS.inserir(id.getText(), r);
        return r;
    }

    private boolean identifierInUse(String id){
        return TS.existeix(id);
    }

    private boolean identifierInUseLocal(String id){
        return TS.existeixLocal(id);
    }

    // -------------------------------------------------------------------------
    // PARAMETER / TYPE HELPERS
    // -------------------------------------------------------------------------

    private static class ParamInfo {
        final String name;
        final C_TYPE type;
        final boolean entsor;
        final boolean isVector;
        final Registre typeReg;
        final int line;

        ParamInfo(String name, C_TYPE type, boolean entsor, int line) {
            this.name = name;
            this.type = type;
            this.entsor = entsor;
            this.isVector = false;
            this.typeReg = null;
            this.line = line;
        }

        ParamInfo(String name, C_TYPE elemType, boolean entsor, boolean isVector,
                  Registre typeReg, int line) {
            this.name = name;
            this.type = elemType;
            this.entsor = entsor;
            this.isVector = isVector;
            this.typeReg = typeReg;
            this.line = line;
        }
    }

    private static class TypeInfo {
        final C_TYPE elemType;
        final boolean isVector;
        final boolean isTuple;
        final Registre reg;

        TypeInfo(C_TYPE elemType) {
            this.elemType = elemType;
            this.isVector = false;
            this.isTuple = false;
            this.reg = null;
        }

        TypeInfo(C_TYPE elemType, boolean isVector, boolean isTuple, Registre reg) {
            this.elemType = elemType;
            this.isVector = isVector;
            this.isTuple = isTuple;
            this.reg = reg;
        }
    }

    private List<ParamInfo> parseParams(LANSetParser.Formal_parametersContext fparams) {
        List<ParamInfo> result = new java.util.ArrayList<>();
        if (fparams == null) return result;

        boolean pendingEntsor = false;
        TypeInfo pendingTypeInfo = null;

        for (int ci = 0; ci < fparams.getChildCount(); ci++) {
            ParseTree child = fparams.getChild(ci);
            if (child instanceof TerminalNode) {
                TerminalNode tn = (TerminalNode) child;
                int tt = tn.getSymbol().getType();
                if (tt == KW_INOUT) {
                    pendingEntsor = true;
                } else if (tt == KW_IN) {
                    pendingEntsor = false;
                } else if (tt == TK_COMMA) {
                    pendingEntsor = false;
                } else if (tt == TK_IDENTIFIER && pendingTypeInfo != null) {
                    result.add(new ParamInfo(tn.getText(), pendingTypeInfo.elemType,
                            pendingEntsor, pendingTypeInfo.isVector,
                            pendingTypeInfo.reg, tn.getSymbol().getLine()));
                    pendingTypeInfo = null;
                    pendingEntsor = false;
                }
            } else if (child instanceof LANSetParser.TypeContext) {
                LANSetParser.TypeContext typeCtx = (LANSetParser.TypeContext) child;
                visit(typeCtx);
                pendingTypeInfo = resolveTypeCtxFull(typeCtx);
            }
        }

        return result;
    }

    private TypeInfo resolveTypeCtxFull(LANSetParser.TypeContext typeCtx) {
        String typeName = typeCtx.typ.getText();
        try {
            C_TYPE t = C_TYPE.fromString(typeName);
            if (Companion.isBasetype(t)) return new TypeInfo(t);
        } catch (IllegalArgumentException ignored) {}

        Registre typeReg = TS.obtenir(typeName);
        if (typeReg == null) {
            errorSemantic = true;
            Companion.undefinedTypeError(typeName, typeCtx.line);
            return new TypeInfo(C_TYPE.INVALID_TYPE);
        }
        if (typeReg.getSupertype() == C_SUPERTYPE.ALIAS_SUPERTYPE)
            return new TypeInfo(typeReg.getType());
        if (typeReg.getSupertype() == C_SUPERTYPE.VECTOR_SUPERTYPE)
            return new TypeInfo(typeReg.getType(), true, false, typeReg);
        if (typeReg.getSupertype() == C_SUPERTYPE.TUPLE_SUPERTYPE)
            return new TypeInfo(C_TYPE.INVALID_TYPE, false, true, typeReg);

        return new TypeInfo(C_TYPE.INVALID_TYPE);
    }

    private String buildDescriptor(List<ParamInfo> params, C_TYPE returnType) {
        StringBuilder sb = new StringBuilder("(");
        for (ParamInfo p : params) {
            if (p.isVector) {
                sb.append(p.type == C_TYPE.FLOAT_TYPE ? "[F" : "[I");
            } else if (p.typeReg != null
                    && p.typeReg.getSupertype() == C_SUPERTYPE.TUPLE_SUPERTYPE) {
                List<Registre> fields = p.typeReg.getFields();
                if (fields != null)
                    for (Registre f : fields)
                        sb.append(jvmTypeChar(f.getType()));
            } else if (p.entsor) {
                sb.append(p.type == C_TYPE.FLOAT_TYPE ? "[F" : "[I");
            } else {
                sb.append(jvmTypeChar(p.type));
            }
        }
        sb.append(")");
        sb.append(returnType == C_TYPE.INVALID_TYPE ? "V" : jvmTypeChar(returnType));
        return sb.toString();
    }

    private void emitZeroInit(Vector<Long> code, C_TYPE type, long slot) {
        if (type == C_TYPE.FLOAT_TYPE) {
            code.add(program.FCONST_0);
            code.add(program.FSTORE);
        } else {
            code.add(program.ICONST_0);
            code.add(program.ISTORE);
        }
        code.add(slot);
    }

    private String jvmTypeChar(C_TYPE type) {
        switch (type) {
            case FLOAT_TYPE: return "F";
            case BOOL_TYPE:
            case CHAR_TYPE:
            case INT_TYPE:   return "I";
            default:         return "V";
        }
    }
}
