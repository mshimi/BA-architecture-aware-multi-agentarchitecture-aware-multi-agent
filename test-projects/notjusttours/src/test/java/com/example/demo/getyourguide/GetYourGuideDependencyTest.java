package com.example.demo.getyourguide;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/** The channel has no Java dependency on another business module in either direction. */
class GetYourGuideDependencyTest {
    @Test
    void otherModulesCannotDependOnGetYourGuide() {
        var classes = new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.example.demo");
        noClasses().that().resideOutsideOfPackage("com.example.demo.getyourguide..")
                .should().dependOnClassesThat().resideInAnyPackage("com.example.demo.getyourguide..")
                .check(classes);
    }
    @Test
    void getYourGuideCannotDependOnOtherBusinessModules() {
        var classes=new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS).importPackages("com.example.demo");
        noClasses().that().resideInAPackage("com.example.demo.getyourguide..")
            .should().dependOnClassesThat().resideOutsideOfPackages("com.example.demo.getyourguide..","com.example.demo.shared..","java..","javax..","org..","com.fasterxml..","tools..","jakarta..")
            .check(classes);
    }
}
