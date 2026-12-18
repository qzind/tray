# Agents

Contains Java agent (`-javaagent`) shims to side-load into the JVM at app startup.

> [!NOTE]
> _"Agents can transform classes in arbitrary ways at load time, transform modules, or transform the bytecode of methods of already loaded classes."_  [(oracle.com)](https://docs.oracle.com/en/java/javase/25/docs/api/java.instrument/java/lang/instrument/package-summary.html) 

---

## Usage

To include a javaagent shim, drop it into the `deps/agent` directory and define the property for your platform.

* Apple: `apple.launch.agent`
* Linux: `linux.launch.agent`
* Windows: `windows.launch.agent`

Example: (`build.xml`)
```xml
    <target name="calculate-launch-agent">
        <!-- Add agent here, e.g. "jdk-xxxxxxx.jar" -->
        <property name="apple.launch.agent" value="jdk-xxxxxxx.jar"/>
        <property name="linux.launch.agent" value="jdk-xxxxxxx.jar"/>
        <property name="windows.launch.agent" value="jdk-xxxxxxx.jar"/>
        
        <!-- ... -->
    </target>
```

Or at runtime:
```bash
java -javaagent:agent/jdk-xxxxxxx.jar -jar [jarfile]
```

---

## Folder Structure

```text
deps/agent/
├── README.md              # Folder documentation
└── jdk-xxxxxxx.jar        # Agent JAR
```