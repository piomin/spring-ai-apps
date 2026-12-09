# agent-travel

A multi-agent trip planner built with [Spring AI Agent](https://github.com/spring-projects-experimental/spring-ai-agent) (experimental), exposed as a REST service. It takes the preferences of a traveller apart into criteria, lets the model choose a flight and a hotel from the lists of offers in a database for a few candidate destinations, checks the weather, ranks the destinations, and waits for the user to choose one.

## Architecture

The application is a single agent, a `GraphAgent` without a model of its own, which only orchestrates a graph of nodes. The agents it runs are its sub-agents.

```
GraphAgent "travelAgent"  (no model, orchestration only)
 ├─ analyst   ← sub-agent: preferences -> criteria for flights, hotels and weather + 3 candidates
 ├─ research  ← plain Java node that runs 9 sub-agents in parallel, each gets only its own criteria
 │    ├─ flights × 3 cities   (fast model, gets ALL the flights of the route, chooses one)
 │    ├─ hotels  × 3 cities   (fast model, gets ALL the hotels of the city, chooses one)
 │    └─ weather × 3 cities   (fast model + Open-Meteo)
 ├─ advisor   ← sub-agent: ranks the destinations, then Java joins the ranking with the offers
 └─ choose    ← node without a model, waits for the user
```

| Step | What it does |
|------|--------------|
| `analyst` | Takes the preferences (Markdown) apart into a typed `TripCriteria`: departure city, dates, a short summary, separate criteria for the flight (price, stops, earliest departure, duration), the hotel (price per night, rating, stars, distance to the center, breakfast) and the weather (temperature range), and three candidate cities. It lists the destinations of the departure city with a tool and takes the candidates only from them. A budget given as a total is split between the flight and the nights in the hotel. |
| `research` | For every candidate runs the flights, hotels and weather agents in parallel, each with only its own criteria. The flights and hotels agents call a tool that returns **all** the options and choose one by its id, with a reason. The id is looked up in the database again, so an id the model made up, or a flight of another route, gives no offer instead of a wrong one. The number of candidates is known only after the analyst, so the branches are created in the node with `ParallelExecution` instead of `AgentNodes.parallel`, which takes a fixed list of nodes. |
| `advisor` | Receives a compact report with the real flight, hotel and weather of every destination and returns a ranking with a reason for each. Java joins the ranking with the offers, so the options carry the rows of the database and not what a model says about them. |
| `choose` | Interrupts the run with the options and waits. The run is resumed with the user's answer, a position or a city name. An unknown answer interrupts it again. |

Notes on the design:

- **The graph decides the order of the steps**, not the model. A model decides only inside its own step, for example whether to call its tool or which cities to propose. A different approach is to give the main model the sub-agents as tools (`AgentTools.asToolCallback`), which is better when the flow is not known in advance.
- **Sub-agents are isolated** (`ExecutionContextPropagation.ISOLATED`): each one sees only its own input, not the conversation of the others. This keeps the token usage low.
- **The model chooses, the code verifies.** A tool returns a list, not one "best" row, so the choice is made by the model against the criteria. The model answers with an id, and the offer is always read back from the database.
- **Two models:** a stronger one for the analyst and the advisor, a cheaper one for the agents that choose from a list or call a tool. Both are configurable.
- **Waiting for the user** relies on `CheckpointFeature` with a `FileCheckpointStore`: the state of a trip waiting for a choice is a JSON file, so the trip can be resumed after a restart or a crash of the application.

## Data sources

| Source | Data |
|--------|------|
| Weather | Real: the free [Open-Meteo](https://open-meteo.com) APIs. It uses the same dates one year earlier, because a forecast covers only the next days. |
| Flights, hotels | An in-memory **H2** database, created by Flyway (`db/migration`): `V1` is the schema, `V2` the demo data: 80 return flights (Warsaw and Krakow to 8 cities, 5 per route, early and late, direct and with a stop, cheap and expensive) and 48 hotels (6 per city). The data and the prices are **fictional**. To use real offers, replace the two repositories (`FlightRepository`, `HotelRepository`) with a call to a real API. |

## Running

Set the OpenAI key and start the service. It keeps running and handles any number of trips.

```shell
export OPENAI_API_KEY=<YOUR_OPENAI_API_KEY>
cd spring-ai-agent/agent-travel
mvn spring-boot:run
```

Configuration in `application.properties`:

| Property | Default | Meaning |
|----------|---------|---------|
| `travel.model.reasoning` | `gpt-5` | Model of the analyst and the advisor |
| `travel.model.fast` | `gpt-5-mini` | Model of the flights, hotels and weather agents |
| `travel.profiles-location` | `classpath:preferences/` | Where the named preference profiles are |
| `travel.checkpoint-dir` | `checkpoints` | Directory of the checkpoints of the trips waiting for a choice |

## API

A trip is two requests: the first one returns the ranking and the id of the trip, the second one makes the choice. A request blocks while the agents work.

**1. Start a trip.** Send either the preferences themselves (Markdown) or the name of a profile, never both:

```shell
curl -s -X POST localhost:8080/trips -H 'Content-Type: application/json' \
  -d '{"profile": "city-break"}'

curl -s -X POST localhost:8080/trips -H 'Content-Type: application/json' \
  -d '{"preferences": "# Trip preferences\n- Departing from Warsaw\n- Dates: 2027-05-10 to 2027-05-17\n- Warm, old towns"}'
```

```json
{
  "runId": "5b0e...",
  "status": "WAITING_FOR_CHOICE",
  "recommendation": {
    "ranking": [
      {
        "position": 1, "destination": "Rome", "reason": "...",
        "flight": {"id": 37, "fromCity": "Warsaw", "toCity": "Rome", "airline": "LOT", "departureTime": "09:30",
                   "durationMinutes": 150, "stops": 0, "pricePln": 780},
        "hotel": {"id": 21, "city": "Rome", "name": "Casa Aurora", "stars": 4, "rating": 8.6,
                  "pricePerNightPln": 420, "distanceToCenterKm": 1.2, "breakfastIncluded": true},
        "weather": "Rome: average daytime max 24.0 C, total precipitation 12 mm ..."
      }
    ],
    "summary": "..."
  }
}
```

**2. Choose a destination** with the position or the name from the ranking:

```shell
curl -s -X POST localhost:8080/trips/<runId>/choice -H 'Content-Type: application/json' \
  -d '{"answer": "1"}'
```

```json
{
  "runId": "5b0e...",
  "status": "COMPLETED",
  "chosen": {"position": 1, "destination": "Rome", "reason": "...", "flight": {...}, "hotel": {...}, "weather": "..."},
  "usage": {"prompt": 4210, "completion": 980, "total": 5190}
}
```

Errors are Problem Details (`application/problem+json`), also the unexpected ones, whose response never carries the message of the exception:

| Status | When |
|--------|------|
| 400 | Neither or both of `preferences` and `profile`, an invalid profile name, an empty answer, an unreadable body |
| 404 | Unknown profile, or no trip waiting for a choice with that id (also after it was completed) |
| 422 | Unknown choice. The trip keeps waiting, so the user can answer again |

### Preference profiles

Different sets of preferences are Markdown files in `src/main/resources/preferences/`, named `<profile>.md` (lowercase letters, digits and `-`): `city-break`, `beach-family` and `adventure-budget` are included. Add a file to add a profile, or send the text in the request without any profile. What the analyst can use: the departure city (`Warsaw` or `Krakow` in the demo data), the dates, and anything about the price, stops and time of the flight and the price, rating, stars, distance to the center and breakfast of the hotel.

Trips waiting for a choice are kept by a `FileCheckpointStore`, one JSON file per trip in `travel.checkpoint-dir` (`checkpoints/` by default, ignored by git). They survive a restart of the application, and the file is deleted when the trip is completed. A test (`CheckpointRestartTests`) starts a new agent on the same directory and resumes a trip without any model call.

Limits: nothing expires a trip nobody answers, so its file stays, and the directory is local, so several instances of the application need a shared volume or their own implementation of `CheckpointStore` (it has three methods). `InMemoryCheckpointStore` is the alternative for tests and demos.

## Logs and the conversation with the user

Logs and the conversation with the user are separate. What the user sees and answers goes through the REST API only. Diagnostics go only through SLF4J.

## Logs and token usage

Every graph node is logged. The tokens of every model call are logged at `DEBUG` (`logging.level.pl.piomin.services.travel.agent.TravelLogging=DEBUG`), and the path shows which agent made the call, for example `research[Rome-flights]`. At the end of a trip the total usage, including all sub-agents, is logged and returned in the response.

## Metrics

`spring-boot-starter-actuator` provides a Micrometer `MeterRegistry`, and two kinds of metrics are recorded in it:

- **Spring AI:** the tokens of every `ChatModel` call, measured by Spring AI itself once a `MeterRegistry` is present. Nothing in this module produces them.
- **`TravelMetrics`:** the metrics of the agents, which the Spring AI Agent library does not provide. The city is not a tag, to keep the cardinality low.

| Metric | Tags | Meaning |
|--------|------|---------|
| `travel.agent.started` | `agent` | Agents started: `travel` (the top-level one), `analyst`, `flights`, `hotels`, `weather`, `advisor` |
| `travel.agent.resumed` | `agent` | Agents resumed after waiting for the user |
| `travel.agent.failed` | `agent` | Agents that failed |
| `travel.model.calls` | `agent` | Model calls. An agent calling a tool makes more than one |
| `travel.model.tokens` | `agent`, `type` (`prompt`/`completion`) | Tokens per agent |

The metrics are exposed by the actuator, together with `health`:

```shell
curl -s localhost:8080/actuator/metrics
curl -s 'localhost:8080/actuator/metrics/travel.model.tokens?tag=agent:flights'
```

A meter appears after its first event, so none is listed before the first trip. The list also shows what Spring AI recorded for the model calls.

## Tests

The tests do not call OpenAI. They run the whole flow on `ScriptedChatModel` from `spring-ai-agent-test`, which routes the replies by the content of the prompt, so the order of the parallel calls does not matter, together with a real H2 database migrated by Flyway. The scripted flights and hotels agents call their tool, get the rows of the database and answer with an id, including the negative cases: an id of a flight of another route and a made-up hotel id give no offer.

```shell
mvn test
```
